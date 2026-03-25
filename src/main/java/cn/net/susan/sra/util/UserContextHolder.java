package cn.net.susan.sra.util;

import cn.net.susan.sra.domain.UserContext;
import org.springframework.http.HttpStatus;

public class UserContextHolder {
    private static final ThreadLocal<UserContext> CTX = new ThreadLocal<>();

    public static void set(UserContext context) {
        CTX.set(context);
    }

    public static UserContext get() {
        return CTX.get();
    }

    public static Long getUserId() {
        UserContext c = CTX.get();
        Long userId = c != null ? c.getUserId() : null;
        AssertUtil.notNull(userId, HttpStatus.FORBIDDEN, "FORBIDDEN", "请先登录");
        return userId;
    }

    public static String getUserIdString() {
        return String.valueOf(getUserId());
    }

    public static void clear() {
        CTX.remove();
    }
}
