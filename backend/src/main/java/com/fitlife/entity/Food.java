package com.fitlife.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_food")
public class Food {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;
    private String alias;
    private String pinyin;
    private String category;
    private String brand;

    // 数字结尾的字段无法按下划线规则自动映射，必须显式指定列名
    @TableField("kcal_100g")
    private Double kcal100g;

    @TableField("protein_100g")
    private Double protein100g;

    @TableField("carbs_100g")
    private Double carbs100g;

    @TableField("fat_100g")
    private Double fat100g;

    @TableField("fiber_100g")
    private Double fiber100g;

    @TableField("sodium_100g")
    private Double sodium100g;

    private String unitName;
    private Double unitGrams;
    private Integer source;
    private Long creatorId;
    private Integer status;
    private Integer searchCount;
    private LocalDateTime createdAt;
}
