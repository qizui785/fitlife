package com.fitlife.util;

/**
 * 热量与营养素测算，公式口径集中在此，供业务与 Agent 工具共用
 */
public final class NutritionCalculator {

    /** 下标对应 activity_level：1 久坐 2 轻度 3 中度 4 高强度 */
    private static final double[] ACTIVITY_FACTOR = {1.2, 1.2, 1.375, 1.55, 1.725};

    private NutritionCalculator() {
    }

    /** Mifflin-St Jeor 基础代谢公式 */
    public static int bmr(int gender, double weightKg, double heightCm, int age) {
        double base = 10 * weightKg + 6.25 * heightCm - 5 * age;
        double value = gender == 1 ? base + 5 : base - 161;
        return (int) Math.round(value);
    }

    public static int tdee(int bmr, int activityLevel) {
        int level = Math.min(Math.max(activityLevel, 1), 4);
        return (int) Math.round(bmr * ACTIVITY_FACTOR[level]);
    }

    public static int targetKcal(int bmr, int tdee, int goalType) {
        if (goalType == 1) {
            // 减脂：TDEE 减 20%，但不低于基础代谢的 1.1 倍
            return (int) Math.max(Math.round(tdee * 0.8), Math.round(bmr * 1.1));
        }
        if (goalType == 3) {
            return (int) Math.round(tdee * 1.1);
        }
        return tdee;
    }

    public static Macro splitMacros(int kcal, double weightKg, int goalType) {
        double proteinPerKg = goalType == 1 ? 2.0 : goalType == 3 ? 1.8 : 1.5;
        int protein = (int) Math.round(weightKg * proteinPerKg);
        int fat = (int) Math.round(kcal * 0.25 / 9);
        int carbs = (int) Math.round((kcal - protein * 4 - fat * 9) / 4.0);
        return new Macro(protein, Math.max(carbs, 0), fat);
    }

    public record Macro(int protein, int carbs, int fat) {
    }
}
