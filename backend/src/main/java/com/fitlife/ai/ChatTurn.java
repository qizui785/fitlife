package com.fitlife.ai;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * 一轮对话消息，落 Redis 时序列化成 JSON，role 只有 user / assistant 两种
 */
public record ChatTurn(String role, String content) {

    public static ChatTurn user(String content) {
        return new ChatTurn("user", content);
    }

    public static ChatTurn assistant(String content) {
        return new ChatTurn("assistant", content);
    }

    /** 不参与序列化，否则 Redis 里会多一个 assistant:false 的冗余字段 */
    @JsonIgnore
    public boolean isAssistant() {
        return "assistant".equals(role);
    }
}
