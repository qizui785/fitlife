package com.fitlife.ai;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 大模型配置。base-url 保持 OpenAI 兼容协议，换厂商只改配置不改代码。
 */
@Data
@Component
@ConfigurationProperties(prefix = "fitlife.ai")
public class AiProperties {

    /** 总开关：关掉后 Agent 只走规则链路，不发起任何网络请求 */
    private boolean enabled = false;

    private String baseUrl = "https://api.deepseek.com";

    /** 通过环境变量 AI_API_KEY 注入，不要写死在仓库里 */
    private String apiKey = "";

    private String model = "deepseek-chat";

    private double temperature = 0.3;

    /** 模型调用超时，超时直接降级到规则链路，避免拖死接口 */
    private int timeoutSeconds = 25;

    public boolean ready() {
        return enabled && StringUtils.hasText(apiKey);
    }
}
