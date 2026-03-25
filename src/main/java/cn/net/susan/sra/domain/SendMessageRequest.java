package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotBlank;

/**
 * 助手聊天请求
 * 客户端向智能导购助手发送消息的请求体
 */
public class SendMessageRequest {
    /**
     * 会话ID
     */
    @NotBlank
    private String sessionId;

    /**
     * 用户输入的消息内容
     */
    @NotBlank
    private String message;

    private String userId;

/**
 * 获取 SessionId
 *
 * @return 返回值
 */
    public String getSessionId() {
        return sessionId;
    }

/**
 * 设置 SessionId
 *
 * @param sessionId 参数
 */
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

/**
 * 获取 Message
 *
 * @return 返回值
 */
    public String getMessage() {
        return message;
    }

/**
 * 设置 Message
 *
 * @param message 参数
 */
    public void setMessage(String message) {
        this.message = message;
    }

/**
 * 获取 UserId
 *
 * @return 返回值
 */
    public String getUserId() {
        return userId;
    }

/**
 * 设置 UserId
 *
 * @param userId 参数
 */
    public void setUserId(String userId) {
        this.userId = userId;
    }
}
