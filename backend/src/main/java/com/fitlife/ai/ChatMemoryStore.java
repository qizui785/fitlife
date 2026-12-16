package com.fitlife.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 多轮记忆：每个用户一条 Redis List，存最近若干条原文。
 * 不用 JVM 内存是因为重启即丢，且多实例下不共享；Redis 天然带 TTL 过期。
 * 会话过期策略用滑动窗口：每次写入刷新 30 分钟。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatMemoryStore {

    private static final String KEY_PREFIX = "agent:chat:";

    /** 只保留最近 12 条（约 6 轮），够模型理解指代，又不至于把 token 撑爆 */
    private static final int MAX_MESSAGES = 12;

    private static final Duration TTL = Duration.ofMinutes(30);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public List<ChatTurn> history(Long userId) {
        List<String> raw = redis.opsForList().range(key(userId), -MAX_MESSAGES, -1);
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<ChatTurn> turns = new ArrayList<>(raw.size());
        for (String item : raw) {
            try {
                turns.add(objectMapper.readValue(item, ChatTurn.class));
            } catch (Exception e) {
                log.warn("历史消息反序列化失败，跳过：{}", item);
            }
        }
        return turns;
    }

    public void append(Long userId, ChatTurn turn) {
        if (turn == null || !StringUtils.hasText(turn.content())) {
            return;
        }
        try {
            String key = key(userId);
            redis.opsForList().rightPush(key, objectMapper.writeValueAsString(turn));
            // 裁剪 + 刷新过期时间，两步都在同一个 key 上，不必包事务
            redis.opsForList().trim(key, -MAX_MESSAGES, -1);
            redis.expire(key, TTL);
        } catch (Exception e) {
            // 记忆是增强能力，写失败不能影响本轮回答
            log.warn("写入对话记忆失败：{}", e.getMessage());
        }
    }

    public void clear(Long userId) {
        redis.delete(key(userId));
    }

    private String key(Long userId) {
        return KEY_PREFIX + userId;
    }
}
