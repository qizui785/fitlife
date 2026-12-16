package com.fitlife.service;

import com.fitlife.dto.DailyBoardVO;
import com.fitlife.dto.FoodLogAddRequest;
import com.fitlife.entity.Food;
import com.fitlife.entity.FoodLog;

import java.time.LocalDate;
import java.util.List;

public interface DietService {

    List<Food> searchFood(String keyword, int limit);

    FoodLog addLog(Long userId, FoodLogAddRequest request);

    void removeLog(Long userId, Long logId);

    List<FoodLog> listLogs(Long userId, LocalDate date);

    DailyBoardVO board(Long userId, LocalDate date);

    /** 重算某天汇总，记录增删后调用 */
    void refreshSummary(Long userId, LocalDate date);
}
