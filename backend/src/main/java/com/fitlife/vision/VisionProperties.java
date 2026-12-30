package com.fitlife.vision;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 拍照识别视觉模型配置（阿里云百炼 Qwen-VL，OpenAI 兼容协议）。
 * apiKey 通过环境变量 VISION_API_KEY 注入，不写进仓库。
 */
@Data
@Component
@ConfigurationProperties(prefix = "fitlife.vision")
public class VisionProperties {

    private boolean enabled = true;

    private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";

    private String apiKey = "";

    private String model = "qwen3-vl-plus";

    private int timeoutSeconds = 45;

    /** 每用户每天最多识别次数，防止视觉模型调用费用失控 */
    private int dailyLimit = 30;

    public boolean ready() {
        return enabled && StringUtils.hasText(apiKey);
    }
}
