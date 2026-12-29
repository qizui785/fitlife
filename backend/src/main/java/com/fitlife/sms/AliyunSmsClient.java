package com.fitlife.sms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitlife.common.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 阿里云短信（SendSms 2017-05-25），按 POP RPC 签名规则手工签名，不额外引 SDK 依赖
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AliyunSmsClient {

    private static final String ENDPOINT = "https://dysmsapi.aliyuncs.com/";
    private static final DateTimeFormatter TIMESTAMP_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final SmsProperties properties;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public void send(String phone, String code) {
        SmsProperties.Aliyun cfg = properties.getAliyun();
        Map<String, String> params = new TreeMap<>();
        params.put("AccessKeyId", cfg.getAccessKeyId());
        params.put("Action", "SendSms");
        params.put("Format", "JSON");
        params.put("PhoneNumbers", phone);
        params.put("RegionId", "cn-hangzhou");
        params.put("SignName", cfg.getSignName());
        params.put("SignatureMethod", "HMAC-SHA1");
        params.put("SignatureNonce", UUID.randomUUID().toString());
        params.put("SignatureVersion", "1.0");
        params.put("TemplateCode", cfg.getTemplateCode());
        params.put("TemplateParam", "{\"code\":\"" + code + "\"}");
        params.put("Timestamp", TIMESTAMP_FMT.format(Instant.now()));
        params.put("Version", "2017-05-25");

        String canonicalized = params.entrySet().stream()
                .map(e -> percentEncode(e.getKey()) + "=" + percentEncode(e.getValue()))
                .collect(Collectors.joining("&"));
        String stringToSign = "GET&" + percentEncode("/") + "&" + percentEncode(canonicalized);
        String signature = hmacSha1Base64(stringToSign, cfg.getAccessKeySecret() + "&");

        String url = ENDPOINT + "?Signature=" + percentEncode(signature) + "&" + canonicalized;
        String body;
        try {
            body = restTemplate.getForObject(url, String.class);
        } catch (Exception e) {
            throw new BizException(500, "短信服务调用失败：" + e.getMessage());
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            if (!"OK".equals(node.path("Code").asText())) {
                log.warn("阿里云短信发送失败 body={}", body);
                throw new BizException(500, "短信发送失败：" + node.path("Message").asText("未知错误"));
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(500, "短信响应解析失败");
        }
    }

    private static String percentEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    private static String hmacSha1Base64(String data, String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            return Base64.getEncoder().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("短信签名计算失败", e);
        }
    }
}
