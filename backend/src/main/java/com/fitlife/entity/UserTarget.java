package com.fitlife.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_user_target")
public class UserTarget {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private LocalDate effectiveDate;
    private Integer bmr;
    private Integer tdee;
    private Integer kcal;
    private Integer proteinG;
    private Integer carbsG;
    private Integer fatG;
    private Integer source;
    private LocalDateTime createdAt;
}
