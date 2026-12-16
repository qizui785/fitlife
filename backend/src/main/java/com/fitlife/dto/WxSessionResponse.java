package com.fitlife.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * 微信 jscode2session 返回结构，errmsg 为空表示成功
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class WxSessionResponse {

    private String openid;
    private Integer errcode;
    private String errmsg;
}
