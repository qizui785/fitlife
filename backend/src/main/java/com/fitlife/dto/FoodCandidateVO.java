package com.fitlife.dto;

import lombok.Data;

/** 识别名称未命中食物库时给出的候选 */
@Data
public class FoodCandidateVO {

    private Long id;
    private String name;
    private String category;
    private Double kcal100g;
    private Double protein100g;
    private Double carbs100g;
    private Double fat100g;
    private String unitName;
    private Double unitGrams;
}
