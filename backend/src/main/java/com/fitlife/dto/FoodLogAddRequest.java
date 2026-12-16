package com.fitlife.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
public class FoodLogAddRequest {

    @NotNull(message = "不能为空")
    private Long foodId;

    /** 克数；不传则按份数 × 单位克数换算 */
    private Double amountG;

    private Double quantity;

    /** 1 早餐 2 午餐 3 晚餐 4 加餐 */
    @NotNull(message = "不能为空")
    private Integer meal;

    /** 不传默认今天 */
    private LocalDate logDate;

    /** 1 手动 2 Agent 解析，不传按手动 */
    private Integer source;
}
