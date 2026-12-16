package com.fitlife.ai;

import com.fitlife.common.BizException;
import com.fitlife.dto.AgentChatVO;
import com.fitlife.dto.DailyBoardVO;
import com.fitlife.dto.FoodLogAddRequest;
import com.fitlife.entity.BodyMetric;
import com.fitlife.entity.Food;
import com.fitlife.entity.FoodLog;
import com.fitlife.service.DietService;
import com.fitlife.service.TargetService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Agent 编排层。三条链路各走各的：
 * 1. 记录饮食：规则解析优先，解析不出才让模型做结构化抽取，foodId 一律由后端匹配；
 * 2. 查询/推荐：模型 + 工具调用，模型不可用时走模板回答；
 * 3. 意图识别不出来：给能力清单。
 * 任何一条链路在大模型不可用时都必须能给出结果。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentChatService {

    private static final String CHAT_SYSTEM = """
            你是 FitLife 健身饮食助手。
            回答用中文，60 字以内，直接给结论，不要客套。
            涉及热量、蛋白质、体重等具体数字时，必须先调用工具拿真实数据，禁止自己估算或编造。
            """;

    private final IntentRouter intentRouter;
    private final RuleFoodParser ruleFoodParser;
    private final LlmFoodParser llmFoodParser;
    private final FoodMatcher foodMatcher;
    private final FoodCatalog foodCatalog;
    private final AgentTools agentTools;
    private final DietService dietService;
    private final TargetService targetService;
    private final LlmClient llmClient;
    private final ChatMemoryStore chatMemoryStore;

    public AgentChatVO chat(Long userId, String message) {
        if (message == null || message.isBlank()) {
            throw new BizException(400, "消息不能为空");
        }
        String text = message.trim();
        IntentType intent = intentRouter.route(text);
        log.info("agent 路由 message={} intent={}", text, intent);
        AgentChatVO vo = switch (intent) {
            case LOG_FOOD -> handleLog(userId, text);
            case QUERY_STATUS, QUERY_TREND, RECOMMEND -> handleAsk(userId, text, intent);
            case UNKNOWN -> handleUnknown(userId);
        };
        remember(userId, text, vo.getReply());
        return vo;
    }

    // ------------------------------------------------------------------ 记录

    private AgentChatVO handleLog(Long userId, String text) {
        ParsedMessage ruleParsed = ruleFoodParser.parse(text);
        // 规则命中不代表抽全了（「烤冷面和一杯奶茶」只会命中奶茶），模型可用时补一路，
        // 两路结果按 foodId 去重合并：规则优先，模型补漏，模型挂了规则照样能记
        ParsedMessage llmParsed = llmClient.available() ? llmFoodParser.parse(text) : null;

        if (ruleParsed == null && llmParsed == null) {
            return build(IntentType.LOG_FOOD, "RULE",
                    "这句话里没匹配到食物库的食物，换个常见叫法试试，例如「午饭吃了150克鸡胸肉和一碗米饭」。", userId);
        }

        int meal = ruleParsed != null ? ruleParsed.meal() : llmParsed.meal();
        List<ParsedMessage.Item> items = new ArrayList<>();
        if (ruleParsed != null) {
            items.addAll(ruleParsed.items());
        }
        String source = ruleParsed != null ? "RULE" : "LLM";
        if (llmParsed != null) {
            source = ruleParsed == null ? "LLM" : "MIXED";
            Set<Long> ruleIds = ruleParsed == null ? Set.of() : ruleParsed.items().stream()
                    .map(ParsedMessage.Item::foodId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            for (ParsedMessage.Item item : llmParsed.items()) {
                Food matched = foodMatcher.resolve(item.name()).food();
                if (matched != null && ruleIds.contains(matched.getId())) {
                    continue;
                }
                items.add(item);
            }
        }

        List<FoodLog> logged = new ArrayList<>();
        List<AgentChatVO.Unmatched> unmatched = new ArrayList<>();
        for (ParsedMessage.Item item : items) {
            Food food = findFood(item.foodId());
            if (food == null) {
                FoodMatcher.Match match = foodMatcher.resolve(item.name());
                if (match.hit()) {
                    food = match.food();
                } else {
                    unmatched.add(new AgentChatVO.Unmatched(item.name(), match.candidates()));
                    continue;
                }
            }
            double grams = FoodUnits.toGrams(item.amount(), item.unit(), food);
            if (grams <= 0 || grams > 3000) {
                unmatched.add(new AgentChatVO.Unmatched(item.name(), List.of()));
                continue;
            }
            FoodLogAddRequest request = new FoodLogAddRequest();
            request.setFoodId(food.getId());
            request.setAmountG(grams);
            request.setMeal(meal);
            request.setLogDate(LocalDate.now());
            request.setSource(2);
            logged.add(dietService.addLog(userId, request));
        }

        if (logged.isEmpty() && unmatched.isEmpty()) {
            return build(IntentType.LOG_FOOD, source,
                    "这句话里没匹配到食物库的食物，换个常见叫法试试，例如「午饭吃了150克鸡胸肉和一碗米饭」。", userId);
        }
        AgentChatVO vo = build(IntentType.LOG_FOOD, source, buildLogReply(userId, meal, logged, unmatched), userId);
        vo.setLogged(logged);
        vo.setUnmatched(unmatched);
        return vo;
    }

    private String buildLogReply(Long userId, int meal, List<FoodLog> logged,
                                 List<AgentChatVO.Unmatched> unmatched) {
        StringBuilder sb = new StringBuilder();
        if (!logged.isEmpty()) {
            sb.append("已记录").append(MealTime.name(meal)).append("：")
                    .append(logged.stream()
                            .map(l -> String.format("%s %.0fg（%.0fkcal）", l.getFoodName(), l.getAmountG(), l.getKcal()))
                            .collect(Collectors.joining("、")))
                    .append("。");
            DailyBoardVO board = dietService.board(userId, LocalDate.now());
            sb.append(String.format("今天已摄入 %.0f/%.0f kcal，还能吃 %.0f kcal，蛋白质 %.0f/%.0f g。",
                    board.getIntakeKcal(), num(board.getTargetKcal()), num(board.getRemainKcal()),
                    num(board.getProteinIntake()), num(board.getProteinTarget())));
        }
        if (!unmatched.isEmpty()) {
            String names = unmatched.stream().map(AgentChatVO.Unmatched::getName).collect(Collectors.joining("、"));
            sb.append("食物库里没找到：").append(names).append("。");
            AgentChatVO.Unmatched first = unmatched.stream()
                    .filter(u -> !u.getCandidates().isEmpty()).findFirst().orElse(null);
            if (first != null) {
                sb.append("「").append(first.getName()).append("」是不是这些之一：")
                        .append(first.getCandidates().stream()
                                .map(c -> c.getName() + "(id=" + c.getId() + ")")
                                .collect(Collectors.joining("、")))
                        .append("？");
            }
        }
        return sb.toString();
    }

    // -------------------------------------------------------------- 查询/推荐

    private AgentChatVO handleAsk(Long userId, String text, IntentType intent) {
        String reply = null;
        String source = "RULE";
        if (llmClient.available()) {
            // 带上最近几轮原文，"那这个热量高吗"这种指代才有着落
            reply = llmClient.chat(CHAT_SYSTEM, text, chatMemoryStore.history(userId), agentTools.bind(userId));
            if (reply != null && !reply.isBlank()) {
                source = "LLM";
            } else {
                reply = null;
            }
        }
        if (reply == null) {
            reply = templateAnswer(userId, intent);
        }
        return build(intent, source, reply, userId);
    }

    private String templateAnswer(Long userId, IntentType intent) {
        if (intent == IntentType.QUERY_TREND) {
            return weightTrendText(userId);
        }
        if (intent == IntentType.RECOMMEND) {
            return agentTools.recommendText(userId);
        }
        DailyBoardVO board = dietService.board(userId, LocalDate.now());
        return String.format("今天目标 %.0f kcal，已摄入 %.0f kcal，还能吃 %.0f kcal；"
                        + "蛋白质 %.0f/%.0f g，碳水 %.0f/%.0f g，脂肪 %.0f/%.0f g。",
                num(board.getTargetKcal()), num(board.getIntakeKcal()), num(board.getRemainKcal()),
                num(board.getProteinIntake()), num(board.getProteinTarget()),
                num(board.getCarbsIntake()), num(board.getCarbsTarget()),
                num(board.getFatIntake()), num(board.getFatTarget()));
    }

    private String weightTrendText(Long userId) {
        List<BodyMetric> trend = targetService.weightTrend(userId, 14);
        if (trend.isEmpty()) {
            return "最近14天还没有体重记录，先记一条今天的体重我才能算趋势。";
        }
        BodyMetric first = trend.get(0);
        BodyMetric last = trend.get(trend.size() - 1);
        double delta = num(last.getWeightKg()) - num(first.getWeightKg());
        return String.format("最近14天体重从 %.1fkg 到 %.1fkg，%s %.1fkg。",
                num(first.getWeightKg()), num(last.getWeightKg()),
                delta <= 0 ? "下降" : "上升", Math.abs(delta));
    }

    private AgentChatVO handleUnknown(Long userId) {
        return build(IntentType.UNKNOWN, "RULE",
                "我可以帮你：记录饮食（「午饭吃了150克鸡胸肉」）、查余额（「今天还能吃多少」）、"
                        + "推荐一餐（「晚饭吃什么」）、看体重趋势（「这周体重怎么样」）。", userId);
    }

    // ---------------------------------------------------------------- 流式输出

    /**
     * SSE 流式回答。只有查询/推荐这类由模型生成的文本值得流式推；
     * 记录类要带结构化数据，一次性推完更快也更稳。
     * 事件协议统一为 meta → delta* → done，前端只按一套逻辑处理。
     */
    public SseEmitter chatStream(Long userId, String message) {
        if (message == null || message.isBlank()) {
            throw new BizException(400, "消息不能为空");
        }
        String text = message.trim();
        SseEmitter emitter = new SseEmitter(90_000L);
        IntentType intent = intentRouter.route(text);
        boolean canStream = isAskIntent(intent) && llmClient.available();
        log.info("agent 流式 message={} intent={} canStream={}", text, intent, canStream);

        if (!canStream) {
            AgentChatVO vo;
            try {
                vo = chat(userId, text);
            } catch (Exception e) {
                return fail(emitter, e);
            }
            send(emitter, "meta", Map.of("intent", intent.name(), "source", vo.getSource()));
            send(emitter, "delta", Map.of("text", vo.getReply() == null ? "" : vo.getReply()));
            send(emitter, "done", vo);
            emitter.complete();
            return emitter;
        }

        send(emitter, "meta", Map.of("intent", intent.name(), "source", "LLM"));
        List<ChatTurn> history = chatMemoryStore.history(userId);
        StringBuilder buffer = new StringBuilder();
        llmClient.stream(CHAT_SYSTEM, text, history, agentTools.bind(userId))
                .timeout(Duration.ofSeconds(llmClient.timeoutSeconds()))
                .subscribe(
                        chunk -> {
                            buffer.append(chunk);
                            send(emitter, "delta", Map.of("text", chunk));
                        },
                        error -> {
                            log.warn("流式回答中断，降级为模板：{}", error.getMessage());
                            if (buffer.isEmpty()) {
                                String reply = templateAnswer(userId, intent);
                                send(emitter, "delta", Map.of("text", reply));
                                finish(emitter, userId, text, intent, "RULE", reply);
                            } else {
                                // 已经推了一部分就保留，避免前端文本跳变
                                finish(emitter, userId, text, intent, "LLM", buffer.toString());
                            }
                        },
                        () -> finish(emitter, userId, text, intent, "LLM", buffer.toString()));
        return emitter;
    }

    private void finish(SseEmitter emitter, Long userId, String text, IntentType intent, String source, String reply) {
        String answer = reply == null ? "" : reply;
        remember(userId, text, answer);
        send(emitter, "done", build(intent, source, answer, userId));
        emitter.complete();
    }

    private SseEmitter fail(SseEmitter emitter, Exception e) {
        log.warn("流式接口处理失败：{}", e.getMessage());
        send(emitter, "error", Map.of("msg", e.getMessage() == null ? "服务异常" : e.getMessage()));
        emitter.complete();
        return emitter;
    }

    private void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            // 客户端断开是常态，不值得打断整条链路
            log.debug("SSE 推送失败，客户端可能已断开：{}", e.getMessage());
        }
    }

    private void remember(Long userId, String question, String answer) {
        chatMemoryStore.append(userId, ChatTurn.user(question));
        chatMemoryStore.append(userId, ChatTurn.assistant(answer));
    }

    public void clearMemory(Long userId) {
        chatMemoryStore.clear(userId);
    }

    private static boolean isAskIntent(IntentType intent) {
        return intent == IntentType.QUERY_STATUS
                || intent == IntentType.QUERY_TREND
                || intent == IntentType.RECOMMEND;
    }

    // ------------------------------------------------------------------ 工具

    private AgentChatVO build(IntentType intent, String source, String reply, Long userId) {
        AgentChatVO vo = new AgentChatVO();
        vo.setIntent(intent.name());
        vo.setSource(source);
        vo.setReply(reply);
        vo.setBoard(dietService.board(userId, LocalDate.now()));
        return vo;
    }

    private Food findFood(Long foodId) {
        if (foodId == null) {
            return null;
        }
        return foodCatalog.all().stream()
                .filter(f -> foodId.equals(f.getId()))
                .findFirst()
                .orElse(null);
    }

    private static double num(Number value) {
        return value == null ? 0.0 : value.doubleValue();
    }
}
