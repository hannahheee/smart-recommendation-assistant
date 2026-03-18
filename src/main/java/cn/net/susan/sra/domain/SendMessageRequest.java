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

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }
}
