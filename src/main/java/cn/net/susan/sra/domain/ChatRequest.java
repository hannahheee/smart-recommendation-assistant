package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotBlank;

/**
 * 简单聊天请求
 * 用于不依赖会话的基础对话接口入参
 */
public class ChatRequest {

    /**
     * 用户输入的消息内容
     */
    @NotBlank
    private String message;

    /**
     * 用户ID（可选，字符串形式）
     */
    private String userId;

    private String sessionId;

    private String scene;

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

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getScene() {
        return scene;
    }

    public void setScene(String scene) {
        this.scene = scene;
    }
}
