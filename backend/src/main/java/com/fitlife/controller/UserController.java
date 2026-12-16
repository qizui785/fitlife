package com.fitlife.controller;

import com.fitlife.common.Result;
import com.fitlife.context.UserContext;
import com.fitlife.dto.UserProfileUpdateRequest;
import com.fitlife.entity.User;
import com.fitlife.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/profile")
    public Result<User> profile() {
        return Result.ok(userService.getById(UserContext.userId()));
    }

    /** 档案变更会影响 BMR / 目标热量，保存后顺带重算目标 */
    @PutMapping("/profile")
    public Result<User> update(@Valid @RequestBody UserProfileUpdateRequest request) {
        return Result.ok(userService.updateProfile(UserContext.userId(), request));
    }
}
