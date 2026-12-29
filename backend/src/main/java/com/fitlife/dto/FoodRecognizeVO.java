package com.fitlife.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class FoodRecognizeVO {

    private List<FoodRecognizeItemVO> items;

    private String note;
}
