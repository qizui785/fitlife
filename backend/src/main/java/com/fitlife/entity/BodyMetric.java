package com.fitlife.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_body_metric")
public class BodyMetric {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private LocalDate recordDate;
    private Double weightKg;
    private Double bodyFatPct;
    private Double waistCm;
    private Double hipCm;
    private Double chestCm;
    private Double armCm;
    private Double thighCm;
    private String note;
    private LocalDateTime createdAt;
}
