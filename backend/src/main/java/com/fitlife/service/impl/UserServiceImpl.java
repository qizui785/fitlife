package com.fitlife.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitlife.common.BizException;
import com.fitlife.dto.LoginResponse;
import com.fitlife.dto.UserProfileUpdateRequest;
import com.fitlife.dto.WxSessionResponse;
import com.fitlife.entity.User;
import com.fitlife.interceptor.LoginInterceptor;
import com.fitlife.mapper.UserMapper;
import com.fitlife.service.TargetService;
import com.fitlife.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final String WX_SESSION_URL = "https://api.weixin.qq.com/sns/jscode2session";

    private final UserMapper userMapper;
    private final TargetService targetService;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;

    @Value("${wx.appid}")
    private String appid;

    @Value("${wx.secret}")
    private String secret;

    @Value("${wx.mock:true}")
    private boolean mock;

    @Value("${fitlife.token-ttl-days:7}")
    private long tokenTtlDays;

    @Override
    public LoginResponse login(String code) {
        return loginByOpenid(resolveOpenid(code));
    }

    @Override
    public LoginResponse loginByPhone(String phone) {
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getPhone, phone));
        if (user == null) {
            // phone_ 前缀与微信 openid 隔离，避免与 wx.mock 生成的 mock_ 账号撞车
            user = createDefaultUser("phone_" + phone, phone);
        }
        return new LoginResponse(issueToken(user), user);
    }

    private LoginResponse loginByOpenid(String openid) {
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getOpenid, openid));
        if (user == null) {
            user = createDefaultUser(openid, null);
        }
        return new LoginResponse(issueToken(user), user);
    }

    @Override
    public User getById(Long id) {
        return userMapper.selectById(id);
    }

    @Override
    @Transactional
    public User updateProfile(Long userId, UserProfileUpdateRequest request) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        if (StringUtils.hasText(request.getNickname())) {
            user.setNickname(request.getNickname().trim());
        }
        if (request.getGender() != null) {
            user.setGender(request.getGender());
        }
        if (request.getBirthYear() != null) {
            user.setBirthYear(request.getBirthYear());
        }
        if (request.getHeightCm() != null) {
            user.setHeightCm(request.getHeightCm());
        }
        if (request.getActivityLevel() != null) {
            user.setActivityLevel(request.getActivityLevel());
        }
        if (request.getGoalType() != null) {
            user.setGoalType(request.getGoalType());
        }
        if (request.getTargetWeightKg() != null) {
            user.setTargetWeightKg(request.getTargetWeightKg());
        }
        userMapper.updateById(user);

        // 档案变了，今天的目标热量和三大营养素跟着重算
        targetService.recalculate(userId);
        return user;
    }

    private User createDefaultUser(String openid, String phone) {
        User user = new User();
        user.setOpenid(openid);
        user.setPhone(phone);
        String suffix = phone != null
                ? phone.substring(phone.length() - 4)
                : openid.substring(Math.max(0, openid.length() - 4));
        user.setNickname("用户" + suffix);
        user.setGender(0);
        user.setBirthYear(2000);
        user.setHeightCm(new BigDecimal("170.0"));
        user.setActivityLevel(2);
        user.setGoalType(1);
        userMapper.insert(user);
        return user;
    }

    private String issueToken(User user) {
        String token = UUID.randomUUID().toString().replace("-", "");
        try {
            stringRedisTemplate.opsForValue().set(
                    LoginInterceptor.TOKEN_PREFIX + token,
                    objectMapper.writeValueAsString(user),
                    Duration.ofDays(tokenTtlDays));
        } catch (JsonProcessingException e) {
            throw new BizException(500, "登录状态写入失败");
        }
        return token;
    }

    private String resolveOpenid(String code) {
        // 本地开发没有真实 appid 时，用 code 直接伪造 openid
        if (mock) {
            return "mock_" + code;
        }
        String url = WX_SESSION_URL
                + "?appid=" + appid
                + "&secret=" + secret
                + "&js_code=" + code
                + "&grant_type=authorization_code";
        // 微信 jscode2session 返回 JSON 但 Content-Type 是 text/plain，
        // 直接绑定 DTO 会抛 UnknownContentTypeException，所以先按 String 取再用 Jackson 解析
        String body;
        try {
            body = restTemplate.getForObject(url, String.class);
        } catch (Exception e) {
            throw new BizException(401, "微信登录接口调用失败：" + e.getMessage());
        }
        WxSessionResponse response;
        try {
            response = objectMapper.readValue(body, WxSessionResponse.class);
        } catch (Exception e) {
            throw new BizException(401, "微信登录响应解析失败：" + body);
        }
        if (response == null || !StringUtils.hasText(response.getOpenid())) {
            String reason = response == null ? "无响应"
                    : response.getErrmsg() + " (errcode=" + response.getErrcode() + ")";
            throw new BizException(401, "微信登录失败：" + reason);
        }
        return response.getOpenid();
    }
}
