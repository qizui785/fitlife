package com.fitlife.controller;

import com.fitlife.common.Result;
import com.fitlife.context.UserContext;
import com.fitlife.dto.LoginRequest;
import com.fitlife.dto.LoginResponse;
import com.fitlife.entity.User;
import com.fitlife.service.UserService;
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

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(userService.login(request.getCode()));
    }

    @GetMapping("/me")
    public Result<User> me() {
        // token 里缓存的是登录时的用户快照，档案改过之后要以数据库为准
        return Result.ok(userService.getById(UserContext.userId()));
    }
}
