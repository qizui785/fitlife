package com.fitlife.controller;

import com.fitlife.ai.AgentChatService;
import com.fitlife.common.Result;
import com.fitlife.context.UserContext;
import com.fitlife.dto.AgentChatRequest;
import com.fitlife.dto.AgentChatVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
public class AgentController {

    private final AgentChatService agentChatService;

    /** 一句话入口：记录 / 查询 / 推荐都走这一个接口，由意图路由分流 */
    @PostMapping("/chat")
    public Result<AgentChatVO> chat(@Valid @RequestBody AgentChatRequest request) {
        return Result.ok(agentChatService.chat(UserContext.userId(), request.getMessage()));
    }

    /** 流式入口，事件顺序 meta → delta* → done */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@Valid @RequestBody AgentChatRequest request) {
        return agentChatService.chatStream(UserContext.userId(), request.getMessage());
    }

    /** 清空多轮记忆，调试和"重新开始一段对话"用 */
    @DeleteMapping("/memory")
    public Result<Void> clearMemory() {
        agentChatService.clearMemory(UserContext.userId());
        return Result.ok();
    }
}
