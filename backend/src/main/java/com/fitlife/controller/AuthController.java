package com.fitlife.controller;

import com.fitlife.common.Result;
import com.fitlife.context.UserContext;
import com.fitlife.dto.LoginRequest;
import com.fitlife.dto.LoginResponse;
import com.fitlife.dto.PhoneLoginRequest;
import com.fitlife.dto.SmsSendRequest;
import com.fitlife.dto.SmsSendVO;
import com.fitlife.entity.User;
import com.fitlife.service.UserService;
import com.fitlife.sms.SmsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final SmsService smsService;

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(userService.login(request.getCode()));
    }

    /** 网页版：发送手机验证码（60 秒限流，5 分钟有效） */
    @PostMapping("/sms/send")
    public Result<SmsSendVO> sendSmsCode(@Valid @RequestBody SmsSendRequest request) {
        return Result.ok(smsService.sendCode(request.getPhone()));
    }

    /** 网页版：手机号 + 验证码登录，未注册手机号自动注册 */
    @PostMapping("/phone-login")
    public Result<LoginResponse> phoneLogin(@Valid @RequestBody PhoneLoginRequest request) {
        smsService.verify(request.getPhone(), request.getCode());
        return Result.ok(userService.loginByPhone(request.getPhone()));
    }

    @GetMapping("/me")
    public Result<User> me() {
        // token 里缓存的是登录时的用户快照，档案改过之后要以数据库为准
        return Result.ok(userService.getById(UserContext.userId()));
    }
}
