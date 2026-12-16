package com.fitlife.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AgentChatRequest {

    @NotBlank(message = "消息不能为空")
    @Size(max = 500, message = "一句话别超过500字")
    private String message;
}
