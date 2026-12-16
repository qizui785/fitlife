package com.fitlife.ai;

import com.fitlife.entity.Food;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 名称 → 食物库条目 的匹配与打分。模型只负责拆出食物名，
 * foodId 一律由这里给出，杜绝模型编造主键。
 */
@Component
@RequiredArgsConstructor
public class FoodMatcher {

    private static final int MIN_ALIAS_LENGTH = 2;

    private final FoodCatalog foodCatalog;

    /** food 非空表示唯一命中，否则看 candidates */
    public record Match(Food food, List<Food> candidates) {

        public boolean hit() {
            return food != null;
        }
    }

    public Match resolve(String name) {
        String query = name == null ? "" : name.replaceAll("\\s+", "");
        if (query.isEmpty()) {
            return new Match(null, List.of());
        }

        List<Food> all = foodCatalog.all();
        Food best = null;
        int bestScore = 0;
        for (Food food : all) {
            int score = score(food, query);
            if (score > bestScore) {
                bestScore = score;
                best = food;
                if (score == 100) {
                    break;
                }
            }
        }
        if (best != null && bestScore >= 60) {
            return new Match(best, List.of());
        }
        return new Match(null, candidates(all, query, 3));
    }

    private int score(Food food, String query) {
        if (query.length() < MIN_ALIAS_LENGTH) {
            // 单字（饭/肉/蛋）命中率太低，宁可不匹配也不要记错
            return 0;
        }
        String name = food.getName() == null ? "" : food.getName();
        if (query.equals(name)) {
            return 100;
        }
        for (String alias : aliases(food)) {
            if (query.equals(alias)) {
                return 95;
            }
        }
        if (name.contains(query) || (query.contains(name) && name.length() >= MIN_ALIAS_LENGTH)) {
            return 80;
        }
        for (String alias : aliases(food)) {
            if (alias.contains(query) || query.contains(alias)) {
                return 70;
            }
        }
        return 0;
    }

    private List<Food> candidates(List<Food> all, String query, int limit) {
        List<Food> result = new ArrayList<>();
        for (Food food : all) {
            if (score(food, query) > 0) {
                result.add(food);
                if (result.size() >= limit) {
                    break;
                }
            }
        }
        return result;
    }

    /** 别名在库里是逗号分隔的一串 */
    public static List<String> aliases(Food food) {
        String alias = food.getAlias();
        if (alias == null || alias.isBlank()) {
            return List.of();
        }
        return Arrays.stream(alias.split("[,，/、;；]"))
                .map(String::trim)
                .filter(s -> s.length() >= MIN_ALIAS_LENGTH)
                .toList();
    }
}
