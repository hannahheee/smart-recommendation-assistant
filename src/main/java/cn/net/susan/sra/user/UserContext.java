package cn.net.susan.sra.user;

import lombok.Builder;
import lombok.Data;

/**
 * 当前登录用户上下文（ThreadLocal 载体）
 *
 * <p>由 {@link UserContextInterceptor} 在请求进入时解析并写入 {@link UserContextHolder}，
 * 供业务层在一次请求链路内获取用户身份信息。</p>
 *
 * <p>字段说明：</p>
 * <ul>
 *   <li>userId：用户唯一标识</li>
 *   <li>nickname：昵称（可为空）</li>
 *   <li>token：认证令牌（可为空）</li>
 * </ul>
 */
@Data
@Builder
public class UserContext {
    private Long userId;
    private String nickname;
    private String token;
}
