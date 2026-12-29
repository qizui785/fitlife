package com.fitlife.service;

import com.fitlife.dto.LoginResponse;
import com.fitlife.dto.UserProfileUpdateRequest;
import com.fitlife.entity.User;

public interface UserService {

    /**
     * 微信 code 登录，首次登录自动建档
     */
    LoginResponse login(String code);

    /**
     * 网页版手机号登录（验证码已校验），首次登录自动注册建档
     */
    LoginResponse loginByPhone(String phone);

    User getById(Long id);

    /**
     * 更新档案并重算每日目标
     */
    User updateProfile(Long userId, UserProfileUpdateRequest request);
}
