package com.fitlife.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fitlife.common.BizException;
import com.fitlife.dto.DailyBoardVO;
import com.fitlife.dto.FoodLogAddRequest;
import com.fitlife.entity.DailySummary;
import com.fitlife.entity.Food;
import com.fitlife.entity.FoodLog;
import com.fitlife.entity.UserTarget;
import com.fitlife.mapper.DailySummaryMapper;
import com.fitlife.mapper.FoodLogMapper;
import com.fitlife.mapper.FoodMapper;
import com.fitlife.service.DietService;
import com.fitlife.service.TargetService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DietServiceImpl implements DietService {

    private final FoodMapper foodMapper;
    private final FoodLogMapper foodLogMapper;
    private final DailySummaryMapper dailySummaryMapper;
    private final TargetService targetService;

    @Override
    public List<Food> searchFood(String keyword, int limit) {
        LambdaQueryWrapper<Food> wrapper = Wrappers.<Food>lambdaQuery().eq(Food::getStatus, 1);
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(Food::getName, kw)
                    .or().like(Food::getAlias, kw)
                    .or().like(Food::getPinyin, kw.toLowerCase()));
        }
        wrapper.orderByDesc(Food::getSearchCount)
                .orderByAsc(Food::getId)
                .last("limit " + Math.min(Math.max(limit, 1), 50));
        return foodMapper.selectList(wrapper);
    }

    @Override
    @Transactional
    public FoodLog addLog(Long userId, FoodLogAddRequest request) {
        Food food = foodMapper.selectById(request.getFoodId());
        if (food == null || food.getStatus() == null || food.getStatus() != 1) {
            throw new BizException(404, "食物不存在");
        }

        double amountG = resolveAmountG(food, request);
        FoodLog log = new FoodLog();
        log.setUserId(userId);
        log.setLogDate(request.getLogDate() == null ? LocalDate.now() : request.getLogDate());
        log.setMeal(request.getMeal());
        log.setFoodId(food.getId());
        log.setFoodName(food.getName());
        log.setQuantity(request.getQuantity() == null ? 1.0 : request.getQuantity());
        log.setAmountG(round(amountG));

        // 营养值在这里定格成快照，后续食物库改动不影响历史记录
        log.setKcal(round(nullToZero(food.getKcal100g()) * amountG / 100));
        log.setProteinG(round(nullToZero(food.getProtein100g()) * amountG / 100));
        log.setCarbsG(round(nullToZero(food.getCarbs100g()) * amountG / 100));
        log.setFatG(round(nullToZero(food.getFat100g()) * amountG / 100));
        log.setSource(request.getSource() == null ? 1 : request.getSource());

        foodLogMapper.insert(log);
        refreshSummary(userId, log.getLogDate());
        return log;
    }

    @Override
    @Transactional
    public void removeLog(Long userId, Long logId) {
        FoodLog log = foodLogMapper.selectById(logId);
        if (log == null || !log.getUserId().equals(userId)) {
            throw new BizException(404, "记录不存在");
        }
        foodLogMapper.deleteById(logId);
        refreshSummary(userId, log.getLogDate());
    }

    @Override
    public List<FoodLog> listLogs(Long userId, LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        return foodLogMapper.selectList(
                Wrappers.<FoodLog>lambdaQuery()
                        .eq(FoodLog::getUserId, userId)
                        .eq(FoodLog::getLogDate, target)
                        .orderByAsc(FoodLog::getMeal)
                        .orderByAsc(FoodLog::getId));
    }

    @Override
    public DailyBoardVO board(Long userId, LocalDate date) {
        LocalDate targetDate = date == null ? LocalDate.now() : date;
        UserTarget target = targetService.current(userId);

        DailySummary summary = findSummary(userId, targetDate);
        if (summary == null) {
            refreshSummary(userId, targetDate);
            summary = findSummary(userId, targetDate);
        }

        DailyBoardVO vo = new DailyBoardVO();
        vo.setDate(targetDate);
        vo.setTargetKcal(target.getKcal());
        vo.setIntakeKcal(summary.getIntakeKcal());
        vo.setRemainKcal(round(target.getKcal() - nullToZero(summary.getIntakeKcal())));
        vo.setProteinTarget(target.getProteinG().doubleValue());
        vo.setProteinIntake(summary.getProteinG());
        vo.setCarbsTarget(target.getCarbsG().doubleValue());
        vo.setCarbsIntake(summary.getCarbsG());
        vo.setFatTarget(target.getFatG().doubleValue());
        vo.setFatIntake(summary.getFatG());
        vo.setLogCount(summary.getLogCount());
        return vo;
    }

    @Override
    @Transactional
    public void refreshSummary(Long userId, LocalDate date) {
        List<FoodLog> logs = listLogs(userId, date);

        double kcal = 0;
        double protein = 0;
        double carbs = 0;
        double fat = 0;
        for (FoodLog log : logs) {
            kcal += nullToZero(log.getKcal());
            protein += nullToZero(log.getProteinG());
            carbs += nullToZero(log.getCarbsG());
            fat += nullToZero(log.getFatG());
        }

        UserTarget target = targetService.current(userId);
        dailySummaryMapper.delete(Wrappers.<DailySummary>lambdaQuery()
                .eq(DailySummary::getUserId, userId)
                .eq(DailySummary::getSummaryDate, date));

        DailySummary summary = new DailySummary();
        summary.setUserId(userId);
        summary.setSummaryDate(date);
        summary.setTargetKcal(target == null ? 0 : target.getKcal());
        summary.setIntakeKcal(round(kcal));
        summary.setProteinG(round(protein));
        summary.setCarbsG(round(carbs));
        summary.setFatG(round(fat));
        summary.setBurnedKcal(0.0);
        summary.setWaterMl(0);
        summary.setLogCount(logs.size());
        dailySummaryMapper.insert(summary);
    }

    private DailySummary findSummary(Long userId, LocalDate date) {
        return dailySummaryMapper.selectOne(
                Wrappers.<DailySummary>lambdaQuery()
                        .eq(DailySummary::getUserId, userId)
                        .eq(DailySummary::getSummaryDate, date));
    }

    private double resolveAmountG(Food food, FoodLogAddRequest request) {
        if (request.getAmountG() != null && request.getAmountG() > 0) {
            return request.getAmountG();
        }
        double quantity = request.getQuantity() == null ? 1.0 : request.getQuantity();
        double unitGrams = food.getUnitGrams() == null || food.getUnitGrams() <= 0 ? 100.0 : food.getUnitGrams();
        return quantity * unitGrams;
    }

    private static double nullToZero(Double value) {
        return value == null ? 0.0 : value;
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
