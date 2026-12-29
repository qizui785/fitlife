package com.fitlife.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 轻量启动迁移：已有数据库不会重新执行 sql/01-schema.sql，这里补齐新增列
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchemaMigration implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        addPhoneColumnIfAbsent();
    }

    private void addPhoneColumnIfAbsent() {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'app_user' AND COLUMN_NAME = 'phone'",
                    Integer.class);
            if (count != null && count == 0) {
                jdbcTemplate.execute("ALTER TABLE app_user "
                        + "ADD COLUMN phone VARCHAR(20) DEFAULT NULL COMMENT '手机号，网页版登录标识', "
                        + "ADD UNIQUE KEY uk_phone (phone)");
                log.info("已为 app_user 补充 phone 列与唯一索引");
            }
        } catch (Exception e) {
            log.warn("app_user.phone 迁移检查失败：{}", e.getMessage());
        }
    }
}
