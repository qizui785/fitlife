package com.fitlife.ai;

import com.fitlife.entity.Food;

/**
 * 数量 + 单位 → 克数。食物库里每种食物自带常用单位（碗/个/片）对应的克数，
 * 换算口径只在这里维护，规则解析和模型解析共用。
 */
public final class FoodUnits {

    private FoodUnits() {
    }

    public static double toGrams(Double amount, String unit, Food food) {
        double value = amount == null || amount <= 0 ? 1.0 : amount;
        String u = unit == null ? "" : unit.trim();
        return switch (u) {
            case "千克", "kg", "KG" -> value * 1000;
            case "斤" -> value * 500;
            case "两" -> value * 50;
            case "克", "g", "G", "毫升", "ml", "ML" -> value;
            // 碗/个/片/杯/份/勺 等量词，或模型没给单位：按该食物的单位克数换算
            default -> value * unitGrams(food);
        };
    }

    public static double unitGrams(Food food) {
        Double grams = food == null ? null : food.getUnitGrams();
        return grams == null || grams <= 0 ? 100.0 : grams;
    }
}
