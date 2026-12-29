package com.fitlife.vision;

import com.fitlife.ai.FoodMatcher;
import com.fitlife.common.BizException;
import com.fitlife.dto.FoodCandidateVO;
import com.fitlife.dto.FoodRecognizeItemVO;
import com.fitlife.dto.FoodRecognizeVO;
import com.fitlife.entity.Food;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 拍照识别业务流程：校验图片 → 限流 → 调 Qwen-VL → 名称匹配自有食物库 → 计算营养值。
 * 识别结果只作为候选草稿返回，由用户确认/改克数后再写入饮食记录。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FoodRecognitionService {

    private static final long MAX_IMAGE_BYTES = 8L * 1024 * 1024;
    private static final int MAX_ITEMS = 8;

    private final VisionProperties properties;
    private final VisionClient visionClient;
    private final FoodMatcher foodMatcher;
    private final StringRedisTemplate stringRedisTemplate;

    public FoodRecognizeVO recognize(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(400, "请选择要识别的图片");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BizException(400, "图片不能超过 8MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new BizException(400, "只支持图片文件");
        }
        if (!properties.ready()) {
            throw new BizException(503, "视觉识别未配置：请在服务器 .env 设置 VISION_API_KEY 后重启服务");
        }
        checkDailyLimit(userId);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BizException(500, "读取图片失败");
        }

        VisionClient.VisionResult result = visionClient.recognize(bytes, contentType);
        List<FoodRecognizeItemVO> items = new ArrayList<>();
        for (VisionClient.VisionFood visionFood : result.foods()) {
            if (items.size() >= MAX_ITEMS) {
                break;
            }
            items.add(toItem(visionFood));
        }
        String note = StringUtils.hasText(result.note())
                ? result.note()
                : "识别结果为预估值，可修改克数后确认";
        return new FoodRecognizeVO(items, note);
    }

    private void checkDailyLimit(Long userId) {
        String key = "vision:limit:" + userId + ":" + LocalDate.now();
        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count == null) {
            return;
        }
        if (count == 1) {
            stringRedisTemplate.expire(key, Duration.ofHours(26));
        }
        if (count > properties.getDailyLimit()) {
            throw new BizException(429, "今日识别次数已达上限（" + properties.getDailyLimit() + " 次/天）");
        }
    }

    private FoodRecognizeItemVO toItem(VisionClient.VisionFood visionFood) {
        double grams = visionFood.grams();
        if (grams <= 0) {
            grams = 100;
        }
        grams = Math.min(grams, 3000);
        grams = Math.max(Math.round(grams), 1);

        FoodRecognizeItemVO item = new FoodRecognizeItemVO();
        item.setRecognizedName(visionFood.name());
        item.setGrams(grams);
        item.setConfidence(visionFood.confidence());

        FoodMatcher.Match match = foodMatcher.resolve(visionFood.name());
        if (match.hit()) {
            fillFood(item, match.food(), grams);
        } else {
            item.setMatched(false);
            item.setFoodName(visionFood.name());
            item.setKcal(0D);
            item.setProteinG(0D);
            item.setCarbsG(0D);
            item.setFatG(0D);
            item.setCandidates(match.candidates().stream().map(this::toCandidate).toList());
        }
        return item;
    }

    private void fillFood(FoodRecognizeItemVO item, Food food, double grams) {
        item.setMatched(true);
        item.setFoodId(food.getId());
        item.setFoodName(food.getName());
        item.setKcal100g(food.getKcal100g());
        item.setProtein100g(food.getProtein100g());
        item.setCarbs100g(food.getCarbs100g());
        item.setFat100g(food.getFat100g());
        item.setUnitName(food.getUnitName());
        item.setUnitGrams(food.getUnitGrams());
        item.setKcal(per100(food.getKcal100g(), grams));
        item.setProteinG(per100(food.getProtein100g(), grams));
        item.setCarbsG(per100(food.getCarbs100g(), grams));
        item.setFatG(per100(food.getFat100g(), grams));
    }

    private FoodCandidateVO toCandidate(Food food) {
        FoodCandidateVO vo = new FoodCandidateVO();
        vo.setId(food.getId());
        vo.setName(food.getName());
        vo.setCategory(food.getCategory());
        vo.setKcal100g(food.getKcal100g());
        vo.setProtein100g(food.getProtein100g());
        vo.setCarbs100g(food.getCarbs100g());
        vo.setFat100g(food.getFat100g());
        vo.setUnitName(food.getUnitName());
        vo.setUnitGrams(food.getUnitGrams());
        return vo;
    }

    private double per100(Double valuePer100, double grams) {
        double value = valuePer100 == null ? 0 : valuePer100;
        return Math.round(value * grams / 10.0) / 10.0;
    }
}
