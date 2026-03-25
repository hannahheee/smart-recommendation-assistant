package cn.net.susan.sra.web.interceptor;

import cn.net.susan.sra.client.api.MallUserClient;
import cn.net.susan.sra.config.AuthProperties;
import cn.net.susan.sra.domain.UserContext;
import cn.net.susan.sra.util.AssertUtil;
import cn.net.susan.sra.util.UserContextHolder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.AntPathMatcher;

@Component
public class UserContextInterceptor implements HandlerInterceptor {

    private final ObjectMapper objectMapper;
    @Autowired(required = false)
    private AuthProperties authProperties;
    @Autowired
    private ObjectProvider<MallUserClient> mallUserClientProvider;

    public UserContextInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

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
        String nickname = fetchNickname(userId);
        UserContextHolder.set(UserContext.builder().userId(userId).nickname(nickname).token(token).build());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContextHolder.clear();
    }

    private String fetchNickname(Long userId) {
        try {
            MallUserClient client = mallUserClientProvider != null ? mallUserClientProvider.getIfAvailable() : null;
            if (client == null) {
                return null;
            }
            Map<String, Object> profile = client.getProfile(userId);
            if (profile == null || profile.isEmpty()) {
                return null;
            }
            Object v = profile.get("nickname");
            return v != null ? String.valueOf(v) : null;
        } catch (Exception e) {
            return null;
        }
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
            JsonNode payload = objectMapper.readTree(payloadRaw);
            for (String key : List.of("userId", "uid", "id", "sub")) {
                JsonNode node = payload != null ? payload.get(key) : null;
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
