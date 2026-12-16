package com.fitlife.ai;

import java.util.List;

/**
 * 一句话解析出来的结果：餐次 + 若干食物项。
 * 规则解析和模型解析都产出这个结构，后续处理不分来源。
 */
public record ParsedMessage(int meal, List<Item> items) {

    /**
     * @param name   食物名
     * @param amount 数量，null 表示用户没说
     * @param unit   单位，null 表示按该食物的常用单位算一份
     * @param foodId 规则解析时已命中的食物 id，模型解析恒为 null
     */
    public record Item(String name, Double amount, String unit, Long foodId) {

        public static Item ofFood(String name, Double amount, String unit, Long foodId) {
            return new Item(name, amount, unit, foodId);
        }

        public static Item ofName(String name, Double amount, String unit) {
            return new Item(name, amount, unit, null);
        }
    }
}
