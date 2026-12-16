package com.fitlife.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class DailyBoardVO {

    private LocalDate date;

    private Integer targetKcal;
    private Double intakeKcal;
    private Double remainKcal;

    private Double proteinIntake;
    private Double proteinTarget;
    private Double carbsIntake;
    private Double carbsTarget;
    private Double fatIntake;
    private Double fatTarget;

    private Integer logCount;
}
