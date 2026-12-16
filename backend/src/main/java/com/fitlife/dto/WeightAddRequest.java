package com.fitlife.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.time.LocalDate;

@Data
public class WeightAddRequest {

    @NotNull(message = "不能为空")
    @Positive(message = "必须大于 0")
    private Double weightKg;

    private Double bodyFatPct;

    /** 不传默认今天 */
    private LocalDate recordDate;
}
