package com.fitlife.controller;

import com.fitlife.common.Result;
import com.fitlife.context.UserContext;
import com.fitlife.dto.DailyBoardVO;
import com.fitlife.dto.FoodLogAddRequest;
import com.fitlife.entity.FoodLog;
import com.fitlife.service.DietService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DietLogController {

    private final DietService dietService;

    @PostMapping("/food-log")
    public Result<FoodLog> add(@Valid @RequestBody FoodLogAddRequest request) {
        return Result.ok(dietService.addLog(UserContext.userId(), request));
    }

    @DeleteMapping("/food-log/{id}")
    public Result<Void> remove(@PathVariable Long id) {
        dietService.removeLog(UserContext.userId(), id);
        return Result.ok();
    }

    @GetMapping("/food-log")
    public Result<List<FoodLog>> list(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(dietService.listLogs(UserContext.userId(), date));
    }

    @GetMapping("/summary/today")
    public Result<DailyBoardVO> board(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(dietService.board(UserContext.userId(), date));
    }
}
