package com.fitlife.ai;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 模型结构化抽取：只负责把口语拆成「食物名 + 数量 + 单位」，
 * 不产出 foodId，匹配和入库仍由后端完成，避免模型幻觉写脏数据。
 */
@Component
@RequiredArgsConstructor
public class LlmFoodParser {

    private static final String SYSTEM = """
            你是中文饮食记录抽取器，把一句话拆成结构化数据，只输出 JSON，不要 markdown 代码块，不要解释。
            输出格式：
            {"meal":"breakfast|lunch|dinner|snack","items":[{"name":"食物名","amount":1,"unit":"g"}]}
            规则：
            1. name 只保留食物本名，去掉品牌、口味、数量和修饰词；
            2. amount 必须是数字，用户没说数量就填 1；
            3. unit 只能取 g、碗、个、片、杯、份 之一，用户说了克数就用 g；
            4. 拿不准的食物保留用户原词，不要替用户猜测或编造。
            """;

    private final LlmClient llmClient;

    public ParsedMessage parse(String message) {
        JsonNode node = llmClient.chatJson(SYSTEM, message);
        if (node == null) {
            return null;
        }
        int meal = switch (node.path("meal").asText("")) {
            case "breakfast" -> 1;
            case "lunch" -> 2;
            case "dinner" -> 3;
            case "snack" -> 4;
            default -> MealTime.detect(message);
        };

        List<ParsedMessage.Item> items = new ArrayList<>();
        for (JsonNode item : node.path("items")) {
            String name = item.path("name").asText("").trim();
            if (name.isEmpty()) {
                continue;
            }
            double amount = item.path("amount").asDouble(1);
            String unit = item.path("unit").asText("g");
            items.add(ParsedMessage.Item.ofName(name, amount, unit));
        }
        return items.isEmpty() ? null : new ParsedMessage(meal, items);
    }
}
