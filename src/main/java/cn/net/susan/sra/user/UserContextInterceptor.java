package cn.net.susan.sra.user;

import cn.net.susan.sra.client.api.MallUserClient;
import cn.net.susan.sra.config.AuthProperties;
import cn.net.susan.sra.util.AssertUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.AntPathMatcher;

/**
 * 用户上下文拦截器
 *
 * <p>在请求进入 Controller 之前解析当前用户身份，并写入 {@link UserContextHolder}：
 * 业务代码可以通过 {@link UserContextHolder#getUserId()} 直接获取用户ID。</p>
 *
 * <p>支持多种来源的身份解析：</p>
 * <ul>
 *   <li>请求头：X-User-Id / X-User-Nickname 等</li>
 *   <li>Authorization：Bearer Token（支持解析 JWT payload 中的 userId / uid / sub）</li>
 *   <li>Cookie：SRA_TOKEN</li>
 * </ul>
 *
 * <p>对于配置允许匿名访问的 GET 路径（AuthProperties.anonymousGetPaths），将跳过登录校验。</p>
 */
@Component
public class UserContextInterceptor implements HandlerInterceptor {

    private final ObjectMapper objectMapper;
    @Autowired(required = false)
    private AuthProperties authProperties;
    @Autowired(required = false)
    private ObjectProvider<MallUserClient> mallUserClientProvider;

    public UserContextInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 请求进入前：解析并写入用户上下文
     *
     * <p>若当前路径允许匿名访问，则直接放行；否则必须解析出有效 userId。</p>
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  处理器
     * @return true 继续执行；false 中断请求
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String uri = request != null ? request.getRequestURI() : null;
        String method = request != null ? request.getMethod() : null;
        if (isAnonymousAllowed(uri, method)) {
            return true;
        }
        Long userId = resolveCurrentUserId(request);
        AssertUtil.state(userId != null && userId > 0, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "未登录或登录信息失效");
        String token = readBearerToken(request);
        String nickname = resolveNickname(request, token);
        UserContextHolder.set(UserContext.builder().userId(userId).nickname(nickname).token(token).build());
        return true;
    }

    /**
     * 请求完成后：清理线程上下文
     *
     * <p>必须清理 ThreadLocal，防止线程复用导致的上下文串号。</p>
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  处理器
     * @param ex       异常（可为空）
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContextHolder.clear();
    }

    private String resolveNickname(HttpServletRequest request, String token) {
        String fromHeader = firstNonBlank(
                request != null ? request.getHeader("X-User-Nickname") : null,
                request != null ? request.getHeader("X-User-Name") : null,
                request != null ? request.getHeader("X-Nickname") : null
        );
        if (StringUtils.hasText(fromHeader)) {
            return fromHeader.trim();
        }
        String fromJwt = parseStringClaimFromJwt(token, List.of("nickname", "nickName", "username", "userName", "name"));
        if (StringUtils.hasText(fromJwt)) {
            return fromJwt;
        }
        return fetchNicknameFromRemote();
    }

    private String fetchNicknameFromRemote() {
        try {
            MallUserClient client = mallUserClientProvider != null ? mallUserClientProvider.getIfAvailable() : null;
            if (client == null) {
                return null;
            }
            Map<String, Object> body = client.getCurrentUserInfo();
            if (body == null || body.isEmpty()) {
                return null;
            }
            Object dataObj = body.get("data");
            if (dataObj instanceof Map<?, ?> dataMap) {
                String nested = firstNonBlank(
                        objectToString(dataMap.get("nickName")),
                        objectToString(dataMap.get("nickname")),
                        objectToString(dataMap.get("userName")),
                        objectToString(dataMap.get("username")),
                        objectToString(dataMap.get("name")),
                        objectToString(dataMap.get("realName"))
                );
                if (StringUtils.hasText(nested)) {
                    return nested;
                }
            }
            return firstNonBlank(
                    objectToString(body.get("nickName")),
                    objectToString(body.get("nickname")),
                    objectToString(body.get("userName")),
                    objectToString(body.get("username")),
                    objectToString(body.get("name")),
                    objectToString(body.get("realName"))
            );
        } catch (Exception e) {
            return null;
        }
    }

    private String objectToString(Object raw) {
        if (raw == null) {
            return null;
        }
        String text = String.valueOf(raw);
        return StringUtils.hasText(text) ? text.trim() : null;
    }

    private String firstNonBlank(String... values) {
        if (values == null || values.length == 0) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private Long resolveCurrentUserId(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String headerUserId = request.getHeader("X-User-Id");
        Long fromHeader = parseLongOrNull(headerUserId);
        if (fromHeader != null) {
            return fromHeader;
        }
        String token = readBearerToken(request);
        if (!StringUtils.hasText(token)) {
            return null;
        }
        Long fromJwt = parseUserIdFromJwt(token);
        if (fromJwt != null) {
            return fromJwt;
        }
        return parseLongOrNull(token);
    }

    private String readBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        String raw = StringUtils.hasText(authorization) ? authorization.trim() : null;
        if (raw == null) {
            raw = readCookie(request, "SRA_TOKEN");
        }
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String s = raw.trim();
        if (s.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length())) {
            s = s.substring("Bearer ".length()).trim();
        }
        return s.isBlank() ? null : s;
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
            if (!Objects.equals(name, cookie.getName())) {
                continue;
            }
            String v = cookie.getValue();
            return StringUtils.hasText(v) ? v : null;
        }
        return null;
    }

    private Long parseUserIdFromJwt(String token) {
        JsonNode payload = parseJwtPayload(token);
        if (payload == null || payload.isNull()) {
            return null;
        }
        for (String key : List.of("userId", "uid", "id", "sub")) {
            JsonNode node = payload.get(key);
            if (node == null || node.isNull()) {
                continue;
            }
            String raw = node.isNumber() ? node.asText() : node.asText(null);
            Long id = parseLongOrNull(raw);
            if (id != null) {
                return id;
            }
        }
        return null;
    }

    private String parseStringClaimFromJwt(String token, List<String> keys) {
        JsonNode payload = parseJwtPayload(token);
        if (payload == null || payload.isNull() || keys == null || keys.isEmpty()) {
            return null;
        }
        for (String key : keys) {
            if (!StringUtils.hasText(key)) {
                continue;
            }
            JsonNode node = payload.get(key);
            if (node == null || node.isNull()) {
                continue;
            }
            String value = node.asText(null);
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private JsonNode parseJwtPayload(String token) {
        String jwt = token != null ? token.trim() : "";
        String[] parts = jwt.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        String payloadRaw;
        try {
            payloadRaw = new String(java.util.Base64.getUrlDecoder().decode(parts[1]));
        } catch (Exception e) {
            return null;
        }
        if (payloadRaw.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(payloadRaw);
        } catch (Exception e) {
            return null;
        }
    }

    private Long parseLongOrNull(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isAnonymousAllowed(String uri, String method) {
        if (uri == null || method == null) {
            return false;
        }
        if (!"GET".equalsIgnoreCase(method)) {
            return false;
        }
        AntPathMatcher matcher = new AntPathMatcher();
        List<String> paths = authProperties != null ? authProperties.getAnonymousGetPaths() : List.of();
        for (String p : paths) {
            if (StringUtils.hasText(p) && matcher.match(p.trim(), uri)) {
                return true;
            }
        }
        return false;
    }
}
