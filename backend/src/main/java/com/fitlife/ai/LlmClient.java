package com.fitlife.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 大模型统一出口，只做四件事：
 * 1. 有 key 才建 ChatClient，没 key 时 available() 返回 false，业务层据此降级；
 * 2. 同步调用带超时，超时/报错返回 null；
 * 3. 流式调用返回 Flux，超时由调用方用 timeout 兜底；
 * 4. 把模型输出里的 JSON 抠出来，容忍 ```json 包裹和前后废话。
 * 历史消息按 system → history → user 的顺序拼，保证角色顺序符合协议。
 */
@Slf4j
@Component
public class LlmClient {

    private final AiProperties props;
    private final ChatClient chatClient;
    private final ExecutorService executor;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public LlmClient(AiProperties props) {
        this.props = props;
        this.executor = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "llm-caller");
            t.setDaemon(true);
            return t;
        });

        ChatClient client = null;
        if (props.ready()) {
            try {
                OpenAiApi api = OpenAiApi.builder()
                        .baseUrl(props.getBaseUrl())
                        .apiKey(props.getApiKey())
                        .restClientBuilder(RestClient.builder())
                        .build();
                OpenAiChatModel model = OpenAiChatModel.builder()
                        .openAiApi(api)
                        .defaultOptions(OpenAiChatOptions.builder()
                                .model(props.getModel())
                                .temperature(props.getTemperature())
                                .build())
                        .build();
                client = ChatClient.builder(model).build();
                log.info("LLM 就绪 baseUrl={} model={}", props.getBaseUrl(), props.getModel());
            } catch (Exception e) {
                log.error("LLM 初始化失败，Agent 降级为规则模式：{}", e.getMessage());
            }
        } else {
            log.info("未配置 fitlife.ai.api-key，Agent 以规则模式运行");
        }
        this.chatClient = client;
    }

    public boolean available() {
        return chatClient != null;
    }

    public int timeoutSeconds() {
        return props.getTimeoutSeconds();
    }

    /**
     * 同步对话，tools 非空时由 Spring AI 执行工具调用循环。
     *
     * @return 模型回答；不可用、超时、报错时返回 null
     */
    public String chat(String system, String user, List<ChatTurn> history, Object... tools) {
        if (chatClient == null) {
            return null;
        }
        Future<String> future = executor.submit(() -> buildSpec(system, user, history, tools).call().content());
        try {
            return future.get(props.getTimeoutSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.warn("LLM 调用超时 {}s，降级到规则链路", props.getTimeoutSeconds());
        } catch (Exception e) {
            log.warn("LLM 调用失败，降级到规则链路：{}", e.getMessage());
        }
        return null;
    }

    /**
     * 流式对话，返回增量文本。模型不可用时返回空流，由调用方决定降级内容。
     */
    public Flux<String> stream(String system, String user, List<ChatTurn> history, Object... tools) {
        if (chatClient == null) {
            return Flux.empty();
        }
        return buildSpec(system, user, history, tools).stream().content();
    }

    /** 要求模型输出 JSON 的场景统一走这里，解析失败返回 null */
    public JsonNode chatJson(String system, String user) {
        String raw = chat(system, user, List.of());
        return raw == null ? null : parseJson(raw);
    }

    public JsonNode parseJson(String raw) {
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            log.warn("模型输出不含 JSON：{}", raw);
            return null;
        }
        try {
            return objectMapper.readTree(raw.substring(start, end + 1));
        } catch (Exception e) {
            log.warn("模型输出 JSON 解析失败：{}", raw);
            return null;
        }
    }

    private ChatClient.ChatClientRequestSpec buildSpec(String system, String user, List<ChatTurn> history,
                                                       Object... tools) {
        List<Message> messages = new ArrayList<>();
        if (StringUtils.hasText(system)) {
            messages.add(new SystemMessage(system));
        }
        if (history != null) {
            for (ChatTurn turn : history) {
                messages.add(turn.isAssistant()
                        ? new AssistantMessage(turn.content())
                        : new UserMessage(turn.content()));
            }
        }
        messages.add(new UserMessage(user));

        ChatClient.ChatClientRequestSpec spec = chatClient.prompt().messages(messages.toArray(Message[]::new));
        if (tools != null && tools.length > 0) {
            spec = spec.tools(tools);
        }
        return spec;
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
