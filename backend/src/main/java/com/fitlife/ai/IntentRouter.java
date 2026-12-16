package com.fitlife.ai;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 意图路由：规则优先，规则认不出才花钱问模型。
 * 这样常见说法零延迟零成本，模型只处理长尾表达。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntentRouter {

    private final LlmClient llmClient;

    /** 推荐必须排在记录前面，"晚饭吃什么"不能被当成记了一条晚饭 */
    private static final List<String> RECOMMEND_WORDS = List.of("推荐", "吃什么", "吃点什么", "搭配", "配一", "建议吃", "换点");
    private static final List<String> LOG_WORDS = List.of("吃了", "喝了", "吃的是", "点了", "来了一", "早餐", "早饭", "午饭", "午餐", "晚饭", "晚餐", "加餐", "夜宵", "宵夜", "记一下", "记录");
    private static final List<String> TREND_WORDS = List.of("体重", "瘦了", "胖了", "轻了", "重了", "趋势", "变化", "掉秤");
    private static final List<String> STATUS_WORDS = List.of("还能吃", "还能喝", "剩", "够不够", "达标", "超标", "热量", "卡路里", "蛋白", "碳水", "脂肪", "今天吃了多少", "摄入");

    private static final String SYSTEM = """
            你是意图分类器，只输出 JSON，不要解释。
            可选意图：
            LOG_FOOD 用户在描述自己吃了/喝了什么
            QUERY_STATUS 用户在问今天的热量或营养素摄入、剩余额度
            QUERY_TREND 用户在问体重变化趋势
            RECOMMEND 用户想要饮食推荐
            UNKNOWN 以上都不像
            输出格式：{"intent":"LOG_FOOD"}
            """;

    public IntentType route(String message) {
        String text = message.replaceAll("\\s+", "");
        if (containsAny(text, RECOMMEND_WORDS)) {
            return IntentType.RECOMMEND;
        }
        if (containsAny(text, LOG_WORDS)) {
            return IntentType.LOG_FOOD;
        }
        if (containsAny(text, TREND_WORDS)) {
            return IntentType.QUERY_TREND;
        }
        if (containsAny(text, STATUS_WORDS)) {
            return IntentType.QUERY_STATUS;
        }
        return routeByLlm(text);
    }

    private IntentType routeByLlm(String text) {
        if (!llmClient.available()) {
            return IntentType.UNKNOWN;
        }
        var node = llmClient.chatJson(SYSTEM, text);
        if (node == null) {
            return IntentType.UNKNOWN;
        }
        try {
            return IntentType.valueOf(node.path("intent").asText("UNKNOWN"));
        } catch (IllegalArgumentException e) {
            return IntentType.UNKNOWN;
        }
    }

    private static boolean containsAny(String text, List<String> words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }
}
