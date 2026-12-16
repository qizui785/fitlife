package com.fitlife.service;

import com.fitlife.entity.BodyMetric;
import com.fitlife.entity.UserTarget;

import java.time.LocalDate;
import java.util.List;

public interface TargetService {

    /** 取当前生效目标，不存在则按档案自动测算一次 */
    UserTarget current(Long userId);

    /** 强制重算并写入今天的版本（同一天覆盖） */
    UserTarget recalculate(Long userId);

    BodyMetric saveWeight(Long userId, Double weightKg, Double bodyFatPct, LocalDate recordDate);

    List<BodyMetric> weightTrend(Long userId, int days);
}
