package com.fitlife.controller;

import com.fitlife.common.Result;
import com.fitlife.context.UserContext;
import com.fitlife.dto.WeightAddRequest;
import com.fitlife.entity.BodyMetric;
import com.fitlife.entity.UserTarget;
import com.fitlife.service.TargetService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TargetController {

    private final TargetService targetService;

    @GetMapping("/target")
    public Result<UserTarget> current() {
        return Result.ok(targetService.current(UserContext.userId()));
    }

    @PostMapping("/target/recalculate")
    public Result<UserTarget> recalculate() {
        return Result.ok(targetService.recalculate(UserContext.userId()));
    }

    @PostMapping("/body/weight")
    public Result<BodyMetric> saveWeight(@Valid @RequestBody WeightAddRequest request) {
        return Result.ok(targetService.saveWeight(
                UserContext.userId(), request.getWeightKg(), request.getBodyFatPct(), request.getRecordDate()));
    }

    @GetMapping("/body/weight")
    public Result<List<BodyMetric>> trend(@RequestParam(defaultValue = "30") int days) {
        return Result.ok(targetService.weightTrend(UserContext.userId(), days));
    }
}
