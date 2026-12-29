package com.fitlife.dto;

import lombok.Data;

import java.util.List;

/** 图片识别出的单个食物项（营养值由后端按食物库计算，模型只给名称与克数） */
@Data
public class FoodRecognizeItemVO {

    /** 模型识别出的原始名称 */
    private String recognizedName;

    /** 是否成功匹配到食物库 */
    private Boolean matched;

    private Long foodId;
    private String foodName;

    /** 预估克数 */
    private Double grams;

    /** 按预估克数算出的营养值 */
    private Double kcal;
    private Double proteinG;
    private Double carbsG;
    private Double fatG;

    /** 100g 营养值，前端改克数时用于实时重算 */
    private Double kcal100g;
    private Double protein100g;
    private Double carbs100g;
    private Double fat100g;
    private String unitName;
    private Double unitGrams;

    private Double confidence;

    /** 未匹配时的候选食物，前端让用户点选 */
    private List<FoodCandidateVO> candidates;
}
