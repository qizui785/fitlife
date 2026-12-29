package com.fitlife.sms;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 短信配置：默认 mock 模式（验证码只记日志并回传前端，不真正发短信），
 * 填好阿里云短信签名和模板后把 enabled 打开即可切换为真实发送。
 */
@Data
@Component
@ConfigurationProperties(prefix = "fitlife.sms")
public class SmsProperties {

    private boolean enabled = false;

    private Aliyun aliyun = new Aliyun();

    @Data
    public static class Aliyun {
        private String accessKeyId = "";
        private String accessKeySecret = "";
        private String signName = "";
        private String templateCode = "";
    }

    public boolean ready() {
        Aliyun a = aliyun;
        return enabled
                && StringUtils.hasText(a.getAccessKeyId())
                && StringUtils.hasText(a.getAccessKeySecret())
                && StringUtils.hasText(a.getSignName())
                && StringUtils.hasText(a.getTemplateCode());
    }
}
