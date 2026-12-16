package com.fitlife.ai;

import java.time.LocalTime;
import java.util.List;

/**
 * 餐次识别：消息里没写餐次时按当前时间猜
 */
public final class MealTime {

    private static final List<String> BREAKFAST = List.of("早餐", "早饭", "早上", "早点");
    private static final List<String> LUNCH = List.of("午餐", "午饭", "中午", "晌午");
    private static final List<String> DINNER = List.of("晚餐", "晚饭", "晚上", "今晚");
    private static final List<String> SNACK = List.of("加餐", "夜宵", "宵夜", "下午茶", "零食");

    private MealTime() {
    }

    public static int detect(String message) {
        if (containsAny(message, SNACK)) {
            return 4;
        }
        if (containsAny(message, BREAKFAST)) {
            return 1;
        }
        if (containsAny(message, LUNCH)) {
            return 2;
        }
        if (containsAny(message, DINNER)) {
            return 3;
        }
        return byHour(LocalTime.now().getHour());
    }

    public static int byHour(int hour) {
        if (hour < 10) {
            return 1;
        }
        if (hour < 15) {
            return 2;
        }
        if (hour < 21) {
            return 3;
        }
        return 4;
    }

    public static String name(Integer meal) {
        if (meal == null) {
            return "加餐";
        }
        return switch (meal) {
            case 1 -> "早餐";
            case 2 -> "午餐";
            case 3 -> "晚餐";
            default -> "加餐";
        };
    }

    private static boolean containsAny(String message, List<String> words) {
        for (String word : words) {
            if (message.contains(word)) {
                return true;
            }
        }
        return false;
    }
}
