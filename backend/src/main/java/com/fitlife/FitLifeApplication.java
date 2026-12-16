package com.fitlife;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
@MapperScan("com.fitlife.mapper")
public class FitLifeApplication {

    public static void main(String[] args) {
        // 统一按北京时间截取 LocalDate，避免夜间记录跨天
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        SpringApplication.run(FitLifeApplication.class, args);
    }
}
