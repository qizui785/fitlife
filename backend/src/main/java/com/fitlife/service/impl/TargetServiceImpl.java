package com.fitlife.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fitlife.common.BizException;
import com.fitlife.entity.BodyMetric;
import com.fitlife.entity.User;
import com.fitlife.entity.UserTarget;
import com.fitlife.mapper.BodyMetricMapper;
import com.fitlife.mapper.UserMapper;
import com.fitlife.mapper.UserTargetMapper;
import com.fitlife.service.TargetService;
import com.fitlife.util.NutritionCalculator;
import com.fitlife.util.NutritionCalculator.Macro;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TargetServiceImpl implements TargetService {

    private final UserMapper userMapper;
    private final BodyMetricMapper bodyMetricMapper;
    private final UserTargetMapper userTargetMapper;

    @Override
    public UserTarget current(Long userId) {
        UserTarget latest = userTargetMapper.selectOne(
                Wrappers.<UserTarget>lambdaQuery()
                        .eq(UserTarget::getUserId, userId)
                        .le(UserTarget::getEffectiveDate, LocalDate.now())
                        .orderByDesc(UserTarget::getEffectiveDate)
                        .last("limit 1"));
        return latest != null ? latest : recalculate(userId);
    }

    @Override
    @Transactional
    public UserTarget recalculate(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }

        double weight = latestWeight(userId);
        int age = Math.max(1, LocalDate.now().getYear() - user.getBirthYear());
        int gender = user.getGender() == null ? 0 : user.getGender();
        double height = user.getHeightCm() == null ? 170.0 : user.getHeightCm().doubleValue();
        int activity = user.getActivityLevel() == null ? 2 : user.getActivityLevel();
        int goal = user.getGoalType() == null ? 1 : user.getGoalType();

        int bmr = NutritionCalculator.bmr(gender, weight, height, age);
        int tdee = NutritionCalculator.tdee(bmr, activity);
        int kcal = NutritionCalculator.targetKcal(bmr, tdee, goal);
        Macro macro = NutritionCalculator.splitMacros(kcal, weight, goal);

        LocalDate today = LocalDate.now();
        UserTarget target = userTargetMapper.selectOne(
                Wrappers.<UserTarget>lambdaQuery()
                        .eq(UserTarget::getUserId, userId)
                        .eq(UserTarget::getEffectiveDate, today));
        boolean isNew = target == null;
        if (isNew) {
            target = new UserTarget();
            target.setUserId(userId);
            target.setEffectiveDate(today);
        }
        target.setBmr(bmr);
        target.setTdee(tdee);
        target.setKcal(kcal);
        target.setProteinG(macro.protein());
        target.setCarbsG(macro.carbs());
        target.setFatG(macro.fat());
        target.setSource(1);

        if (isNew) {
            userTargetMapper.insert(target);
        } else {
            userTargetMapper.updateById(target);
        }
        return target;
    }

    @Override
    @Transactional
    public BodyMetric saveWeight(Long userId, Double weightKg, Double bodyFatPct, LocalDate recordDate) {
        LocalDate date = recordDate == null ? LocalDate.now() : recordDate;
        BodyMetric metric = bodyMetricMapper.selectOne(
                Wrappers.<BodyMetric>lambdaQuery()
                        .eq(BodyMetric::getUserId, userId)
                        .eq(BodyMetric::getRecordDate, date));
        boolean isNew = metric == null;
        if (isNew) {
            metric = new BodyMetric();
            metric.setUserId(userId);
            metric.setRecordDate(date);
        }
        metric.setWeightKg(weightKg);
        if (bodyFatPct != null) {
            metric.setBodyFatPct(bodyFatPct);
        }
        if (isNew) {
            bodyMetricMapper.insert(metric);
        } else {
            bodyMetricMapper.updateById(metric);
        }
        // 体重变化会影响 BMR，目标同步重算
        recalculate(userId);
        return metric;
    }

    @Override
    public List<BodyMetric> weightTrend(Long userId, int days) {
        LocalDate from = LocalDate.now().minusDays(Math.max(days, 1));
        return bodyMetricMapper.selectList(
                Wrappers.<BodyMetric>lambdaQuery()
                        .eq(BodyMetric::getUserId, userId)
                        .ge(BodyMetric::getRecordDate, from)
                        .orderByAsc(BodyMetric::getRecordDate));
    }

    private double latestWeight(Long userId) {
        BodyMetric metric = bodyMetricMapper.selectOne(
                Wrappers.<BodyMetric>lambdaQuery()
                        .eq(BodyMetric::getUserId, userId)
                        .orderByDesc(BodyMetric::getRecordDate)
                        .last("limit 1"));
        return metric == null || metric.getWeightKg() == null ? 60.0 : metric.getWeightKg();
    }
}
