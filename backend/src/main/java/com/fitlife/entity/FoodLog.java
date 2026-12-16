package com.fitlife.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_food_log")
public class FoodLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private LocalDate logDate;
    private Integer meal;
    private Long foodId;
    private String foodName;
    private Double quantity;
    private Double amountG;

    /** 以下营养值均为写入时的快照，不随食物库变更 */
    private Double kcal;
    private Double proteinG;
    private Double carbsG;
    private Double fatG;

    private Integer source;
    private LocalDateTime createdAt;
}
