package com.fitlife.vision;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitlife.common.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 拍照识别：调用阿里云百炼 Qwen-VL（OpenAI 兼容 /chat/completions）。
 * 模型只负责输出「食物名称 + 预估克数 + 置信度」，绝不输出热量数值，
 * 营养值统一由后端用食物库计算，避免模型编造。
 */
@Slf4j
@Component
public class VisionClient {

    private static final String SYSTEM_PROMPT = """
            你是营养师助理，负责识别图片中的食物并估算可食重量。
            只输出 JSON，不要输出任何其他文字或代码块标记，格式如下：
            {"items":[{"name":"食物名称","grams":200,"confidence":0.85}],"note":"可选说明"}
            要求：
            1. name 使用常见中文食物名，尽量简短规范（如 米饭、番茄炒蛋、鸡胸肉、可乐）
            2. grams 为整数，表示该食物的实际可食重量（克），拿不准时按常见一份估算
            3. 只列主要食物，最多 6 种，不要列油、盐、酱、醋等调料
            4. confidence 取值 0~1
            5. 没有识别到食物时返回 {"items":[],"note":"未识别到食物"}
            """;

    private final VisionProperties props;
    private final ObjectMapper objectMapper = new ObjectMapper();
    // 强制 HTTP/1.1：JDK HttpClient 默认尝试 HTTP/2，部分网关会直接 reset 连接
    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public VisionClient(VisionProperties props) {
        this.props = props;
    }

    public record VisionFood(String name, double grams, double confidence) {
    }

    public record VisionResult(List<VisionFood> foods, String note) {
    }

    public VisionResult recognize(byte[] imageBytes, String mimeType) {
        if (!props.ready()) {
            throw new BizException(503, "视觉识别未配置：请在服务器 .env 设置 VISION_API_KEY 后重启服务");
        }
        String base64 = Base64.getEncoder().encodeToString(imageBytes);
        String dataUrl = "data:" + (StringUtils.hasText(mimeType) ? mimeType : "image/jpeg") + ";base64," + base64;

        Map<String, Object> body = new HashMap<>();
        body.put("model", props.getModel());
        body.put("temperature", 0.1);
        Map<String, Object> system = Map.of("role", "system", "content", SYSTEM_PROMPT);
        Map<String, Object> imagePart = Map.of(
                "type", "image_url",
                "image_url", Map.of("url", dataUrl));
        Map<String, Object> textPart = Map.of(
                "type", "text",
                "text", "请识别图片中的食物并按要求输出 JSON");
        Map<String, Object> user = Map.of("role", "user", "content", List.of(imagePart, textPart));
        body.put("messages", List.of(system, user));

        String requestJson;
        try {
            requestJson = objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new BizException(500, "请求构造失败");
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(props.getBaseUrl().replaceAll("/+$", "") + "/chat/completions"))
                .timeout(Duration.ofSeconds(props.getTimeoutSeconds()))
                .header("Authorization", "Bearer " + props.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestJson, StandardCharsets.UTF_8))
                .build();

        String responseBody;
        try {
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            responseBody = response.body();
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Qwen-VL 调用失败 status={} body={}", response.statusCode(), abbreviate(responseBody));
                throw new BizException(502, "视觉模型调用失败：" + extractError(responseBody));
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Qwen-VL 调用异常：{}", e.toString());
            throw new BizException(502, "视觉模型调用失败，请稍后重试");
        }
        return parse(responseBody);
    }

    private VisionResult parse(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
            String content;
            if (contentNode.isArray()) {
                StringBuilder sb = new StringBuilder();
                for (JsonNode node : contentNode) {
                    sb.append(node.path("text").asText(""));
                }
                content = sb.toString();
            } else {
                content = contentNode.asText("");
            }
            int start = content.indexOf('{');
            int end = content.lastIndexOf('}');
            if (start < 0 || end <= start) {
                log.warn("Qwen-VL 输出不含 JSON：{}", abbreviate(content));
                throw new BizException(502, "识别结果格式异常，请重试");
            }
            JsonNode payload = objectMapper.readTree(content.substring(start, end + 1));
            List<VisionFood> foods = new ArrayList<>();
            for (JsonNode item : payload.path("items")) {
                String name = item.path("name").asText("").trim();
                if (name.isEmpty()) {
                    continue;
                }
                foods.add(new VisionFood(
                        name,
                        item.path("grams").asDouble(100),
                        item.path("confidence").asDouble(0.7)));
            }
            return new VisionResult(foods, payload.path("note").asText(""));
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Qwen-VL 响应解析失败：{}", e.getMessage());
            throw new BizException(502, "识别结果解析失败，请重试");
        }
    }

    private String extractError(String body) {
        try {
            JsonNode node = objectMapper.readTree(body);
            String msg = node.path("error").path("message").asText("");
            if (StringUtils.hasText(msg)) {
                return msg;
            }
            msg = node.path("message").asText("");
            if (StringUtils.hasText(msg)) {
                return msg;
            }
        } catch (Exception ignored) {
            // 错误响应不是 JSON 时走兜底文案
        }
        return "服务异常，请稍后重试";
    }

    private String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }
}
