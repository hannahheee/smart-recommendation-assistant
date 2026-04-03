package cn.net.susan.sra.config;

import cn.net.susan.sra.user.UserContextInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 配置类：AuthWebMvcConfig
 */
@Configuration
public class AuthWebMvcConfig implements WebMvcConfigurer {
    @Autowired
    private UserContextInterceptor userContextInterceptor;

    /**
     * 新增Interceptors
     *
     * @param registry 参数
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(userContextInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/login");
        registry.addInterceptor(new LoginRequiredInterceptor())
                .addPathPatterns("/chat", "/orders/**", "/cart", "/pay", "/favorites", "/recommendations")
                .excludePathPatterns("/login");
    }


    static class LoginRequiredInterceptor implements HandlerInterceptor {

        private static final String TOKEN_COOKIE_NAME = "SRA_TOKEN";
        private static final java.util.Set<String> ALLOW_METHODS = java.util.Set.of("GET", "HEAD");

        @Override
        public boolean preHandle(jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response, Object handler) throws Exception {
            if (request == null || response == null) {
                return true;
            }
            String method = request.getMethod();
            if (org.springframework.util.StringUtils.hasText(method) && !ALLOW_METHODS.contains(method.toUpperCase())) {
                return true;
            }
            if (hasLoginToken(request)) {
                return true;
            }
            response.sendRedirect("/login");
            return false;
        }

        private boolean hasLoginToken(jakarta.servlet.http.HttpServletRequest request) {
            String authorization = request.getHeader("Authorization");
            if (org.springframework.util.StringUtils.hasText(authorization)) {
                return true;
            }
            jakarta.servlet.http.Cookie[] cookies = request.getCookies();
            if (cookies == null || cookies.length == 0) {
                return false;
            }
            for (jakarta.servlet.http.Cookie cookie : cookies) {
                if (cookie == null) {
                    continue;
                }
                if (!TOKEN_COOKIE_NAME.equals(cookie.getName())) {
                    continue;
                }
                return org.springframework.util.StringUtils.hasText(cookie.getValue());
            }
            return false;
        }
    }
}
