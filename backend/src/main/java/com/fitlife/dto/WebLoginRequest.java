package com.fitlife.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 网页版匿名登录：浏览器 localStorage 里的设备码换 token，不依赖微信
 */
@Data
public class WebLoginRequest {

    @NotBlank(message = "不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_-]{8,64}$", message = "格式不正确")
    private String deviceId;
}
