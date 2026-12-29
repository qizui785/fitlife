package com.fitlife.sms;

import com.fitlife.common.BizException;
import com.fitlife.dto.SmsSendVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;

/**
 * 手机验证码：Redis 存 5 分钟，60 秒内不可重复发送
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmsService {

    private static final String CODE_KEY = "sms:code:";
    private static final String LIMIT_KEY = "sms:limit:";
    private static final int CODE_TTL_SECONDS = 300;
    private static final int RESEND_SECONDS = 60;

    private final StringRedisTemplate stringRedisTemplate;
    private final SmsProperties smsProperties;
    private final AliyunSmsClient aliyunSmsClient;
    private final SecureRandom random = new SecureRandom();

    public SmsSendVO sendCode(String phone) {
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(LIMIT_KEY + phone))) {
            throw new BizException(429, "发送太频繁，请 60 秒后再试");
        }
        String code = String.format("%06d", random.nextInt(1_000_000));
        stringRedisTemplate.opsForValue().set(CODE_KEY + phone, code, Duration.ofSeconds(CODE_TTL_SECONDS));
        stringRedisTemplate.opsForValue().set(LIMIT_KEY + phone, "1", Duration.ofSeconds(RESEND_SECONDS));

        boolean mock = !smsProperties.ready();
        if (mock) {
            log.info("【短信 mock】手机号 {} 验证码 {}，{} 秒内有效", phone, code, CODE_TTL_SECONDS);
        } else {
            try {
                aliyunSmsClient.send(phone, code);
            } catch (RuntimeException e) {
                // 真实短信没发出去，清掉验证码和限流，允许用户立即重试
                stringRedisTemplate.delete(CODE_KEY + phone);
                stringRedisTemplate.delete(LIMIT_KEY + phone);
                throw e;
            }
        }
        return new SmsSendVO(CODE_TTL_SECONDS, mock, mock ? code : null);
    }

    public void verify(String phone, String code) {
        String cached = stringRedisTemplate.opsForValue().get(CODE_KEY + phone);
        if (cached == null || !cached.equals(code)) {
            throw new BizException(400, "验证码不正确或已过期");
        }
        // 验证码一次性使用
        stringRedisTemplate.delete(CODE_KEY + phone);
    }
}
