package com.fitlife.controller;

import com.fitlife.common.Result;
import com.fitlife.entity.Food;
import com.fitlife.service.DietService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/food")
@RequiredArgsConstructor
public class FoodController {

    private final DietService dietService;

    @GetMapping("/search")
    public Result<List<Food>> search(@RequestParam(required = false) String keyword,
                                     @RequestParam(defaultValue = "20") int limit) {
        return Result.ok(dietService.searchFood(keyword, limit));
    }
}
