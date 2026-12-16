package com.fitlife.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 小程序「我的」页档案编辑，字段都为可选，只更新传了的项
 */
@Data
public class UserProfileUpdateRequest {

    @Size(max = 32, message = "长度不能超过 32")
    private String nickname;

    /** 0 未知 1 男 2 女 */
    @Min(value = 0, message = "取值范围 0-2")
    @Max(value = 2, message = "取值范围 0-2")
    private Integer gender;

    @Min(value = 1900, message = "不小于 1900")
    @Max(value = 2020, message = "不大于 2020")
    private Integer birthYear;

    @DecimalMin(value = "100.0", message = "不小于 100")
    @DecimalMax(value = "250.0", message = "不大于 250")
    private BigDecimal heightCm;

    /** 1 久坐 2 轻度 3 中度 4 高强度 */
    @Min(value = 1, message = "取值范围 1-4")
    @Max(value = 4, message = "取值范围 1-4")
    private Integer activityLevel;

    /** 1 减脂 2 维持 3 增肌 */
    @Min(value = 1, message = "取值范围 1-3")
    @Max(value = 3, message = "取值范围 1-3")
    private Integer goalType;

    @DecimalMin(value = "30.0", message = "不小于 30")
    @DecimalMax(value = "200.0", message = "不大于 200")
    private BigDecimal targetWeightKg;
}
