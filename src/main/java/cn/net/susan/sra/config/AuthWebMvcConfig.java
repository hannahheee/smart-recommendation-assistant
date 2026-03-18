package cn.net.susan.sra.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AuthWebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginRequiredInterceptor())
                .addPathPatterns("/chat", "/orders/**", "/cart", "/pay", "/favorites", "/recommendations")
                .excludePathPatterns("/login");
    }

    static class LoginRequiredInterceptor implements HandlerInterceptor {

        private static final String TOKEN_COOKIE_NAME = "SRA_TOKEN";
        private static final Set<String> ALLOW_METHODS = Set.of("GET", "HEAD");

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
            if (request == null || response == null) {
                return true;
            }
            String method = request.getMethod();
            if (StringUtils.hasText(method) && !ALLOW_METHODS.contains(method.toUpperCase())) {
                return true;
            }
            if (hasLoginToken(request)) {
                return true;
            }
            response.sendRedirect("/login");
            return false;
        }

        private boolean hasLoginToken(HttpServletRequest request) {
            String authorization = request.getHeader("Authorization");
            if (StringUtils.hasText(authorization)) {
                return true;
            }
            Cookie[] cookies = request.getCookies();
            if (cookies == null || cookies.length == 0) {
                return false;
            }
            for (Cookie cookie : cookies) {
                if (cookie == null) {
                    continue;
                }
                if (!TOKEN_COOKIE_NAME.equals(cookie.getName())) {
                    continue;
                }
                return StringUtils.hasText(cookie.getValue());
            }
            return false;
        }
    }
}
