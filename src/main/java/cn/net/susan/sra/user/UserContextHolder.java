package cn.net.susan.sra.user;

import cn.net.susan.sra.util.AssertUtil;
import org.springframework.http.HttpStatus;

/**
 * 用户上下文持有器（ThreadLocal）
 *
 * <p>用于在一次 HTTP 请求处理链路内保存并读取当前用户信息，避免在各层方法间层层传递 userId。</p>
 *
 * <p>写入与清理由 {@link UserContextInterceptor} 负责：</p>
 * <ul>
 *   <li>preHandle：解析用户身份并调用 {@link #set(UserContext)}</li>
 *   <li>afterCompletion：调用 {@link #clear()}，防止线程复用导致的上下文泄漏</li>
 * </ul>
 */
public class UserContextHolder {
    private static final ThreadLocal<UserContext> CTX = new ThreadLocal<>();

    /**
     * 写入当前请求的用户上下文
     *
     * @param context 当前用户上下文（可为空；为空时将清空当前线程的上下文）
     */
    public static void set(UserContext context) {
        CTX.set(context);
    }

    /**
     * 获取当前线程绑定的用户上下文
     *
     * @return 用户上下文（未登录或未设置时返回 null）
     */
    public static UserContext get() {
        return CTX.get();
    }

    /**
     * 获取当前登录用户ID
     *
     * @return 用户ID
     */
    public static Long getUserId() {
        UserContext c = CTX.get();
        Long userId = c != null ? c.getUserId() : null;
        AssertUtil.notNull(userId, HttpStatus.FORBIDDEN, "FORBIDDEN", "请先登录");
        return userId;
    }

    /**
     * 获取当前登录用户ID字符串
     *
     * @return 用户ID字符串
     */
    public static String getUserIdString() {
        return String.valueOf(getUserId());
    }

    /**
     * 清理当前线程绑定的用户上下文
     */
    public static void clear() {
        CTX.remove();
    }
}
