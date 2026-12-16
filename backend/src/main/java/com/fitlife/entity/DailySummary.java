package com.fitlife.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_daily_summary")
public class DailySummary {

    /** 真实主键是 (user_id, summary_date)，这里指定 user_id 仅为消除 MP 警告，业务不使用 xxById */
    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;
    private LocalDate summaryDate;
    private Integer targetKcal;
    private Double intakeKcal;
    private Double proteinG;
    private Double carbsG;
    private Double fatG;
    private Double burnedKcal;
    private Integer waterMl;
    private Double weightKg;
    private Integer logCount;
    private LocalDateTime updatedAt;
}
