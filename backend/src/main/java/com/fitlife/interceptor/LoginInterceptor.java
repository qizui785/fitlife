package com.fitlife.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitlife.common.Result;
import com.fitlife.context.UserContext;
import com.fitlife.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.time.Duration;

/**
 * 登录校验：token 存 Redis，每次访问滑动续期
 */
@Component
@RequiredArgsConstructor
public class LoginInterceptor implements HandlerInterceptor {

    public static final String TOKEN_HEADER = "Authorization";
    public static final String TOKEN_PREFIX = "login:token:";

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${fitlife.token-ttl-days:7}")
    private long tokenTtlDays;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String token = resolveToken(request);
        User user = token == null ? null : readUser(token);
        if (user == null) {
            writeUnauthorized(response);
            return false;
        }
        UserContext.set(user);
        stringRedisTemplate.expire(TOKEN_PREFIX + token, Duration.ofDays(tokenTtlDays));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private String resolveToken(HttpServletRequest request) {
        String raw = request.getHeader(TOKEN_HEADER);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        return raw.startsWith("Bearer ") ? raw.substring(7) : raw;
    }

    private User readUser(String token) throws IOException {
        String json = stringRedisTemplate.opsForValue().get(TOKEN_PREFIX + token);
        if (!StringUtils.hasText(json)) {
            return null;
        }
        return objectMapper.readValue(json, User.class);
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(401, "未登录或登录已过期")));
    }
}
