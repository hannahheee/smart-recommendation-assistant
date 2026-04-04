package cn.net.susan.sra.client.config;

import feign.Logger;
import feign.Request;
import feign.RequestInterceptor;
import feign.Response;
import feign.Util;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.util.StringUtils;

/**
 * 配置类：FeignClientLoggingConfig
 */
@Configuration
public class FeignClientLoggingConfig {
    private static final String TOKEN_COOKIE_NAME = "SRA_TOKEN";

    /**
     * 执行 feignLogger
     *
     * @return 返回值
     */
    @Bean
    public Logger feignLogger() {
        return new InfoFeignLogger();
    }

    /**
     * 执行 feignLoggerLevel
     *
     * @return 返回值
     */
    @Bean
    public Logger.Level feignLoggerLevel() {
        return Logger.Level.FULL;
    }

    /**
     * 执行 authTokenRelayInterceptor
     *
     * @return 返回值
     */
    @Bean
    public RequestInterceptor authTokenRelayInterceptor() {
        return template -> {
            if (template == null) {
                return;
            }
            if (template.headers() != null && template.headers().keySet().stream().anyMatch(k -> "authorization".equalsIgnoreCase(k))) {
                return;
            }
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) {
                return;
            }
            HttpServletRequest request = attrs.getRequest();
            if (request == null) {
                return;
            }
            String authorization = request.getHeader("Authorization");
            if (StringUtils.hasText(authorization)) {
                template.header("Authorization", authorization);
                return;
            }
            String token = readCookie(request, TOKEN_COOKIE_NAME);
            if (!StringUtils.hasText(token)) {
                return;
            }
            if (token.startsWith("Bearer ")) {
                template.header("Authorization", token);
                return;
            }
            template.header("Authorization", "Bearer " + token);
        };
    }

    private String readCookie(HttpServletRequest request, String name) {
        if (request == null || !StringUtils.hasText(name)) {
            return null;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null || cookies.length == 0) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (cookie == null) {
                continue;
            }
            if (!name.equals(cookie.getName())) {
                continue;
            }
            String v = cookie.getValue();
            return StringUtils.hasText(v) ? v : null;
        }
        return null;
    }

    @Slf4j
    static class InfoFeignLogger extends Logger {

        private static final int MAX_BODY_CHARS = 4096;
        private static final Pattern SENSITIVE_JSON_PATTERN = Pattern.compile(
                "(?i)\"(password|passwd|token|access_token|refresh_token|secret|authorization)\"\\s*:\\s*\"(.*?)\"");

        @Override
        protected void log(String configKey, String format, Object... args) {
            log.info(String.format(methodTag(configKey) + format, args));
        }

        @Override
        protected void logRequest(String configKey, Level logLevel, Request request) {
            if (logLevel == Level.NONE || request == null) {
                return;
            }
            String method = request.httpMethod() != null ? request.httpMethod().name() : "";
            String url = request.url() != null ? request.url() : "";
            Map<String, Collection<String>> headers = sanitizeHeaders(request.headers());
            String body = readRequestBody(request);
            log.info("http.client.request key={}, method={}, url={}, headers={}, body={}", methodTag(configKey), method, url, headers, body);
        }

        @Override
        protected Response logAndRebufferResponse(String configKey, Level logLevel, Response response, long elapsedTime)
                throws IOException {
            if (logLevel == Level.NONE || response == null) {
                return response;
            }
            int status = response.status();
            String reason = response.reason() != null ? response.reason() : "";
            Map<String, Collection<String>> headers = sanitizeHeaders(response.headers());

            byte[] bodyData = null;
            if (response.body() != null) {
                bodyData = Util.toByteArray(response.body().asInputStream());
            }
            String body = readBody(bodyData, firstHeaderValue(response.headers(), "Content-Type"));
            log.info("http.client.response key={}, status={}, reason={}, costMs={}, headers={}, body={}",
                    methodTag(configKey), status, reason, elapsedTime, headers, body);

            if (bodyData == null) {
                return response;
            }
            return response.toBuilder().body(bodyData).build();
        }

        private String readRequestBody(Request request) {
            if (request == null || request.body() == null || request.body().length == 0) {
                return "";
            }
            String contentType = firstHeaderValue(request.headers(), "Content-Type");
            return readBody(request.body(), contentType);
        }

        private String readBody(byte[] bytes, String contentType) {
            if (bytes == null || bytes.length == 0) {
                return "";
            }
            if (!isReadableContentType(contentType)) {
                return "";
            }
            Charset charset = resolveCharset(contentType);
            String s = new String(bytes, charset);
            return abbreviate(maskSensitiveJson(s));
        }

        private Charset resolveCharset(String contentType) {
            if (!StringUtils.hasText(contentType)) {
                return StandardCharsets.UTF_8;
            }
            try {
                MediaType mt = MediaType.parseMediaType(contentType);
                Charset charset = mt.getCharset();
                return charset != null ? charset : StandardCharsets.UTF_8;
            } catch (Exception e) {
                return StandardCharsets.UTF_8;
            }
        }

        private boolean isReadableContentType(String contentType) {
            if (!StringUtils.hasText(contentType)) {
                return true;
            }
            try {
                MediaType mt = MediaType.parseMediaType(contentType);
                if (MediaType.APPLICATION_JSON.includes(mt)) {
                    return true;
                }
                if (MediaType.TEXT_PLAIN.includes(mt) || MediaType.TEXT_HTML.includes(mt) || MediaType.APPLICATION_XML.includes(mt)) {
                    return true;
                }
                String subtype = mt.getSubtype();
                return subtype != null && subtype.toLowerCase(Locale.ROOT).contains("json");
            } catch (Exception e) {
                return true;
            }
        }

        private Map<String, Collection<String>> sanitizeHeaders(Map<String, Collection<String>> headers) {
            if (headers == null || headers.isEmpty()) {
                return Map.of();
            }
            Map<String, Collection<String>> sanitized = new LinkedHashMap<>();
            for (Map.Entry<String, Collection<String>> e : headers.entrySet()) {
                if (e.getKey() == null) {
                    continue;
                }
                String k = e.getKey();
                String lower = k.toLowerCase(Locale.ROOT);
                if (lower.equals("authorization") || lower.equals("cookie") || lower.equals("set-cookie") || lower.equals("x-auth-token")) {
                    sanitized.put(k, java.util.List.of("***"));
                    continue;
                }
                sanitized.put(k, e.getValue());
            }
            return sanitized;
        }

        private String firstHeaderValue(Map<String, Collection<String>> headers, String name) {
            if (headers == null || name == null) {
                return null;
            }
            for (Map.Entry<String, Collection<String>> e : headers.entrySet()) {
                if (e.getKey() == null) {
                    continue;
                }
                if (!e.getKey().equalsIgnoreCase(name)) {
                    continue;
                }
                Collection<String> values = e.getValue();
                if (values == null || values.isEmpty()) {
                    return null;
                }
                for (String v : values) {
                    if (StringUtils.hasText(v)) {
                        return v;
                    }
                }
                return null;
            }
            return null;
        }

        private String maskSensitiveJson(String s) {
            if (s == null || s.isBlank()) {
                return s == null ? "" : s;
            }
            return SENSITIVE_JSON_PATTERN.matcher(s).replaceAll("\"$1\":\"***\"");
        }

        private String abbreviate(String s) {
            if (s == null) {
                return "";
            }
            String normalized = s.replaceAll("\\s+", " ").trim();
            if (normalized.length() <= MAX_BODY_CHARS) {
                return normalized;
            }
            return normalized.substring(0, MAX_BODY_CHARS) + "...";
        }
    }
}
