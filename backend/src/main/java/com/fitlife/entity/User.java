package com.fitlife.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("app_user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String openid;
    /** 手机号：网页版登录标识，微信登录的用户可为空 */
    private String phone;
    private String nickname;
    private String avatarUrl;
    private Integer gender;
    private Integer birthYear;
    private BigDecimal heightCm;
    private Integer activityLevel;
    private Integer goalType;
    private BigDecimal targetWeightKg;
    private LocalDate targetDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
