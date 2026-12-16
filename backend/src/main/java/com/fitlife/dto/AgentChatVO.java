package com.fitlife.dto;

import lombok.Data;

@Data
public class AgentChatVO {

    /** 识别出的意图：LOG_FOOD / QUERY_STATUS / QUERY_TREND / RECOMMEND / UNKNOWN */
    private String intent;

    /** 本次回答来源：RULE 规则链路 / LLM 大模型链路 */
    private String source;

    private String reply;

    private java.util.List<com.fitlife.entity.FoodLog> logged = new java.util.ArrayList<>();

    private java.util.List<Unmatched> unmatched = new java.util.ArrayList<>();

    private DailyBoardVO board;

    @Data
    public static class Unmatched {

        private final String name;

        private final java.util.List<Candidate> candidates;

        public Unmatched(String name, java.util.List<com.fitlife.entity.Food> candidates) {
            this.name = name;
            this.candidates = candidates.stream().map(Candidate::new).toList();
        }
    }

    @Data
    public static class Candidate {

        private final Long id;

        private final String name;

        private final String unitName;

        private final Double unitGrams;

        public Candidate(com.fitlife.entity.Food food) {
            this.id = food.getId();
            this.name = food.getName();
            this.unitName = food.getUnitName();
            this.unitGrams = food.getUnitGrams();
        }
    }
}
