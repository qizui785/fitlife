package com.fitlife.ai;

import com.fitlife.entity.Food;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 规则抽取：不依赖大模型把「午饭吃了150克鸡胸肉和一碗米饭」拆成结构化数据。
 * 思路是把库里所有食物名/别名在消息里做正向匹配，再去邻近位置找数量与单位。
 * 大模型不可用时这条链路就是全部能力，所以它不是兜底而是主路径。
 */
@Component
@RequiredArgsConstructor
public class RuleFoodParser {

    /** 数字 + 单位，中文量词也算单位，如「一碗」「两个」「半斤」 */
    private static final Pattern AMOUNT = Pattern.compile(
            "(\\d+(?:\\.\\d+)?|[零一二两三四五六七八九十半]+)\\s*"
                    + "(千克|kg|KG|克|g|G|毫升|ml|ML|斤|两|碗|个|片|杯|份|勺|只|根|袋|盒|块|串)");

    /** 数量离食物名的最大字符距离，避免把上一句的数字错配过来 */
    private static final int AMOUNT_WINDOW = 8;

    private final FoodCatalog foodCatalog;

    public ParsedMessage parse(String message) {
        List<Hit> hits = collectHits(message);
        if (hits.isEmpty()) {
            return null;
        }
        List<Amount> amounts = collectAmounts(message);
        boolean[] used = new boolean[amounts.size()];

        List<ParsedMessage.Item> items = new ArrayList<>();
        for (Hit hit : hits) {
            Amount amount = nearestAmount(hit, amounts, used);
            items.add(new ParsedMessage.Item(hit.food().getName(),
                    amount == null ? null : amount.value(),
                    amount == null ? null : amount.unit(),
                    hit.food().getId()));
        }
        return new ParsedMessage(MealTime.detect(message), items);
    }

    /** 全库正扫，长词优先，重叠的丢弃（「蛋炒饭」命中后就不再算「米饭」） */
    private List<Hit> collectHits(String message) {
        List<Hit> hits = new ArrayList<>();
        for (Food food : foodCatalog.all()) {
            addHit(message, food.getName(), food, hits);
            for (String alias : FoodMatcher.aliases(food)) {
                addHit(message, alias, food, hits);
            }
        }
        hits.sort(Comparator.comparingInt(Hit::start)
                .thenComparing(Comparator.comparingInt(Hit::end).reversed()));

        List<Hit> accepted = new ArrayList<>();
        for (Hit hit : hits) {
            boolean overlapped = accepted.stream()
                    .anyMatch(a -> hit.start() < a.end() && a.start() < hit.end());
            if (!overlapped) {
                accepted.add(hit);
            }
        }
        return accepted;
    }

    private void addHit(String message, String word, Food food, List<Hit> hits) {
        if (word == null || word.length() < 2) {
            return;
        }
        int index = message.indexOf(word);
        while (index >= 0) {
            hits.add(new Hit(index, index + word.length(), food));
            index = message.indexOf(word, index + 1);
        }
    }

    private List<Amount> collectAmounts(String message) {
        List<Amount> amounts = new ArrayList<>();
        Matcher matcher = AMOUNT.matcher(message);
        while (matcher.find()) {
            Double value = parseNumber(matcher.group(1));
            if (value == null) {
                continue;
            }
            amounts.add(new Amount(matcher.start(), matcher.end(), value, matcher.group(2)));
        }
        return amounts;
    }

    /** 取距离最近的未使用数量，同距离时前面优先（中文习惯「150克鸡胸肉」） */
    private Amount nearestAmount(Hit hit, List<Amount> amounts, boolean[] used) {
        int bestIndex = -1;
        int bestDistance = Integer.MAX_VALUE;
        boolean bestBefore = false;
        for (int i = 0; i < amounts.size(); i++) {
            if (used[i]) {
                continue;
            }
            Amount amount = amounts.get(i);
            boolean before = amount.end() <= hit.start();
            int distance;
            if (before) {
                distance = hit.start() - amount.end();
            } else if (amount.start() >= hit.end()) {
                distance = amount.start() - hit.end();
            } else {
                continue;
            }
            if (distance > AMOUNT_WINDOW) {
                continue;
            }
            boolean better = distance < bestDistance || (distance == bestDistance && before && !bestBefore);
            if (better) {
                bestIndex = i;
                bestDistance = distance;
                bestBefore = before;
            }
        }
        if (bestIndex < 0) {
            return null;
        }
        used[bestIndex] = true;
        return amounts.get(bestIndex);
    }

    private static Double parseNumber(String raw) {
        if (raw.matches("\\d+(?:\\.\\d+)?")) {
            return Double.valueOf(raw);
        }
        if ("半".equals(raw)) {
            return 0.5;
        }
        if (raw.contains("十")) {
            String[] parts = raw.split("十", -1);
            int tens = parts[0].isEmpty() ? 1 : digit(parts[0]);
            int ones = parts.length > 1 && !parts[1].isEmpty() ? digit(parts[1]) : 0;
            return tens < 0 || ones < 0 ? null : (double) (tens * 10 + ones);
        }
        int value = digit(raw);
        return value > 0 ? (double) value : null;
    }

    private static int digit(String text) {
        if ("两".equals(text)) {
            return 2;
        }
        return "零一二三四五六七八九".indexOf(text);
    }

    private record Hit(int start, int end, Food food) {
    }

    private record Amount(int start, int end, double value, String unit) {
    }
}
