package com.fitlife.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fitlife.entity.Food;
import com.fitlife.mapper.FoodMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * 食物库本地缓存。规则解析需要"消息里是否出现某个食物名"的反向匹配，
 * 逐条 LIKE 查库代价太高，全量常驻内存（当前 581 条），10 分钟过期。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FoodCatalog {

    private static final long TTL_MS = 10 * 60 * 1000L;

    private final FoodMapper foodMapper;

    private volatile List<Food> cache = Collections.emptyList();
    private volatile long loadedAt = 0L;

    public List<Food> all() {
        if (System.currentTimeMillis() - loadedAt > TTL_MS) {
            synchronized (this) {
                if (System.currentTimeMillis() - loadedAt > TTL_MS) {
                    cache = foodMapper.selectList(
                            Wrappers.<Food>lambdaQuery().eq(Food::getStatus, 1));
                    loadedAt = System.currentTimeMillis();
                    log.debug("食物库缓存刷新，共 {} 条", cache.size());
                }
            }
        }
        return cache;
    }
}
