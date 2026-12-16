package com.fitlife.ai;

import com.fitlife.dto.DailyBoardVO;
import com.fitlife.dto.FoodLogAddRequest;
import com.fitlife.entity.BodyMetric;
import com.fitlife.entity.Food;
import com.fitlife.entity.FoodLog;
import com.fitlife.service.DietService;
import com.fitlife.service.TargetService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Agent 工具集，全部围绕已有业务能力包装，工具本身不含业务逻辑。
 * 每个请求通过 bind(userId) 拿一个绑定用户的实例：模型调用跑在线程池里，
 * ThreadLocal 的登录上下文传不过去，所以用户身份必须显式携带。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentTools {

    private final DietService dietService;
    private final TargetService targetService;
    private final FoodCatalog foodCatalog;

    public Bound bind(Long userId) {
        return new Bound(userId);
    }

    public class Bound {

        private final Long userId;

        Bound(Long userId) {
            this.userId = userId;
        }

        @Tool(description = "查询某天的热量与三大营养素摄入情况。用户问今天吃了多少、还能吃多少时调用")
        public String getDailySummary(
                @ToolParam(description = "日期，格式 yyyy-MM-dd，查询今天传 null", required = false) String date) {
            DailyBoardVO board = dietService.board(userId, parseDate(date));
            return String.format("日期=%s 目标%.0fkcal 已摄入%.0fkcal 剩余%.0fkcal 蛋白质%.0f/%.0fg 碳水%.0f/%.0fg 脂肪%.0f/%.0fg 记录%d条",
                    board.getDate(), num(board.getTargetKcal()), num(board.getIntakeKcal()), num(board.getRemainKcal()),
                    num(board.getProteinIntake()), num(board.getProteinTarget()),
                    num(board.getCarbsIntake()), num(board.getCarbsTarget()),
                    num(board.getFatIntake()), num(board.getFatTarget()), board.getLogCount());
        }

        @Tool(description = "在食物库中按名称搜索食物，返回食物id和每100g营养值。要把用户说的食物落库前必须先调用它拿到id")
        public String searchFood(@ToolParam(description = "食物名称或关键词，例如 鸡胸肉") String keyword) {
            List<Food> foods = dietService.searchFood(keyword, 5);
            if (foods.isEmpty()) {
                return "食物库没有找到「" + keyword + "」";
            }
            StringBuilder sb = new StringBuilder();
            for (Food food : foods) {
                sb.append(String.format("id=%d 名称=%s 每100g热量%.0fkcal 蛋白%.1fg 碳水%.1fg 脂肪%.1fg 常用单位=%s(%.0fg); ",
                        food.getId(), food.getName(), num(food.getKcal100g()), num(food.getProtein100g()),
                        num(food.getCarbs100g()), num(food.getFat100g()),
                        food.getUnitName(), num(food.getUnitGrams())));
            }
            return sb.toString();
        }

        @Tool(description = "把一条饮食记录写入今天。foodId 必须来自 searchFood 的真实返回，禁止自己编造")
        public String addFoodLog(
                @ToolParam(description = "食物id，来自 searchFood 结果") Long foodId,
                @ToolParam(description = "克数，例如 150") Double amountG,
                @ToolParam(description = "餐次：1早餐 2午餐 3晚餐 4加餐") Integer meal) {
            if (foodId == null) {
                return "缺少 foodId，请先调用 searchFood";
            }
            FoodLogAddRequest request = new FoodLogAddRequest();
            request.setFoodId(foodId);
            request.setAmountG(amountG);
            request.setMeal(meal == null ? MealTime.byHour(java.time.LocalTime.now().getHour()) : meal);
            request.setLogDate(LocalDate.now());
            request.setSource(2);
            FoodLog log = dietService.addLog(userId, request);
            return String.format("已记录 %s %s %.0fg %.0fkcal", MealTime.name(log.getMeal()),
                    log.getFoodName(), num(log.getAmountG()), num(log.getKcal()));
        }

        @Tool(description = "查询最近N天的体重记录，用于回答体重变化趋势")
        public String getWeightTrend(
                @ToolParam(description = "天数，默认7", required = false) Integer days) {
            int span = days == null || days <= 0 ? 7 : Math.min(days, 90);
            List<BodyMetric> trend = targetService.weightTrend(userId, span);
            if (trend.isEmpty()) {
                return "最近" + span + "天没有体重记录";
            }
            BodyMetric first = trend.get(0);
            BodyMetric last = trend.get(trend.size() - 1);
            double delta = last.getWeightKg().doubleValue() - first.getWeightKg().doubleValue();
            return String.format("最近%d天记录%d次，从%.1fkg到%.1fkg，变化%+.1fkg",
                    span, trend.size(), num(first.getWeightKg()), num(last.getWeightKg()), delta);
        }

        @Tool(description = "根据今天剩余热量和蛋白质缺口，从食物库推荐一餐搭配")
        public String recommendMeal() {
            return recommendText(userId);
        }
    }

    /**
     * 推荐算法：蛋白质缺口倒推主菜克数，剩余热量倒推主食克数，再固定一份蔬菜。
     * 纯规则实现，模型只负责把结果说人话，关掉模型也能出方案。
     */
    public String recommendText(Long userId) {
        List<RecommendItem> items = recommend(userId);
        if (items.isEmpty()) {
            return "今天的热量额度基本用完了，建议这一餐只吃蔬菜和蛋白质，或者干脆留到明天。";
        }
        StringBuilder sb = new StringBuilder("推荐这一餐：");
        double kcal = 0;
        double protein = 0;
        for (RecommendItem item : items) {
            sb.append(String.format("%s %.0fg（%.0fkcal）", item.name(), item.grams(), item.kcal()));
            sb.append("、");
            kcal += item.kcal();
            protein += item.protein();
        }
        sb.setLength(sb.length() - 1);
        sb.append(String.format("，合计约%.0fkcal、蛋白质%.0fg。", kcal, protein));
        return sb.toString();
    }

    public List<RecommendItem> recommend(Long userId) {
        DailyBoardVO board = dietService.board(userId, LocalDate.now());
        double remain = num(board.getRemainKcal());
        if (remain < 150) {
            return List.of();
        }
        double proteinGap = Math.max(0, num(board.getProteinTarget()) - num(board.getProteinIntake()));
        double kcalBudget = Math.min(remain * 0.75, 750);
        double proteinNeed = Math.min(Math.max(proteinGap * 0.6, 15), 35);

        List<Food> all = foodCatalog.all();
        // 蛋白源要"高蛋白低热量"，用每100kcal的蛋白量排序，避免选出腐竹这种高热量干货
        Food proteinSource = pick(all, this::isProteinSource,
                Comparator.comparingDouble((Food f) -> num(f.getProtein100g()) / Math.max(num(f.getKcal100g()), 1)));
        // 主食限定为熟制主食（单位克数≥80g、热量≤250kcal/100g），排除粉丝荞麦面这类干重食材
        Food staple = pick(all, this::isStaple,
                Comparator.comparingDouble((Food f) -> num(f.getCarbs100g()) / Math.max(num(f.getKcal100g()), 1)));
        // 蔬菜取低热量里纤维最高的，比单纯挑热量最低更贴近"吃点菜"
        Food vegetable = pick(all, f -> "蔬菜".equals(f.getCategory()) && num(f.getKcal100g()) <= 60,
                Comparator.comparingDouble((Food f) -> num(f.getFiber100g())));

        List<RecommendItem> items = new ArrayList<>();
        double usedKcal = 0;
        if (proteinSource != null) {
            double grams = clampToPortion(proteinNeed / Math.max(num(proteinSource.getProtein100g()), 1) * 100, 50, 200);
            // 主菜最多占本餐预算的一半，避免一份菜把额度吃光
            double maxKcal = kcalBudget * 0.5;
            if (num(proteinSource.getKcal100g()) * grams / 100 > maxKcal) {
                grams = clampToPortion(maxKcal / Math.max(num(proteinSource.getKcal100g()), 1) * 100, 50, 200);
            }
            items.add(toItem(proteinSource, grams));
            usedKcal += items.get(items.size() - 1).kcal();
        }
        if (staple != null) {
            double kcalLeft = Math.max(kcalBudget - usedKcal, 120) * 0.8;
            double grams = clampToPortion(kcalLeft / Math.max(num(staple.getKcal100g()), 1) * 100, 40, 250);
            items.add(toItem(staple, grams));
            usedKcal += items.get(items.size() - 1).kcal();
        }
        if (vegetable != null) {
            items.add(toItem(vegetable, 150));
        }
        return items;
    }

    private boolean isProteinSource(Food food) {
        String category = food.getCategory() == null ? "" : food.getCategory();
        return ("肉蛋".equals(category) || "豆制品".equals(category) || "乳品".equals(category))
                && num(food.getProtein100g()) >= 8
                && num(food.getKcal100g()) <= 350;
    }

    private boolean isStaple(Food food) {
        return "谷薯".equals(food.getCategory())
                && num(food.getCarbs100g()) >= 15
                && num(food.getKcal100g()) <= 250
                && FoodUnits.unitGrams(food) >= 80;
    }

    private Food pick(List<Food> all, java.util.function.Predicate<Food> filter, Comparator<Food> comparator) {
        return all.stream().filter(filter).max(comparator).orElse(null);
    }

    private static double clampToPortion(double grams, double min, double max) {
        double value = Math.min(Math.max(grams, min), max);
        return Math.round(value / 10.0) * 10;
    }

    private static RecommendItem toItem(Food food, double grams) {
        double ratio = grams / 100.0;
        return new RecommendItem(food.getName(), grams,
                Math.round(num(food.getKcal100g()) * ratio * 10) / 10.0,
                Math.round(num(food.getProtein100g()) * ratio * 10) / 10.0);
    }

    private static LocalDate parseDate(String date) {
        if (date == null || date.isBlank() || "null".equals(date)) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(date.trim());
        } catch (DateTimeParseException e) {
            return LocalDate.now();
        }
    }

    private static double num(Number value) {
        return value == null ? 0.0 : value.doubleValue();
    }

    public record RecommendItem(String name, double grams, double kcal, double protein) {
    }
}
