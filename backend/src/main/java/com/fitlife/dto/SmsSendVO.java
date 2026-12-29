package com.fitlife.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class SmsSendVO {

    /** 验证码有效期（秒） */
    private int expireSeconds;

    /** 是否 mock 模式（未配置真实短信服务时直接回传验证码，方便自用） */
    private boolean mock;

    /** 仅 mock 模式有值 */
    private String devCode;
}
