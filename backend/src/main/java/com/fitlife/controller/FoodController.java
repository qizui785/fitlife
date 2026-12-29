package com.fitlife.controller;

import com.fitlife.common.Result;
import com.fitlife.context.UserContext;
import com.fitlife.dto.FoodRecognizeVO;
import com.fitlife.entity.Food;
import com.fitlife.service.DietService;
import com.fitlife.vision.FoodRecognitionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/food")
@RequiredArgsConstructor
public class FoodController {

    private final DietService dietService;
    private final FoodRecognitionService foodRecognitionService;

    @GetMapping("/search")
    public Result<List<Food>> search(@RequestParam(required = false) String keyword,
                                     @RequestParam(defaultValue = "20") int limit) {
        return Result.ok(dietService.searchFood(keyword, limit));
    }

    /** 拍照识别食物：只返回候选草稿（名称/克数/营养），需用户确认后再写记录 */
    @PostMapping(value = "/recognize", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<FoodRecognizeVO> recognize(@RequestParam("file") MultipartFile file) {
        return Result.ok(foodRecognitionService.recognize(UserContext.userId(), file));
    }
}
