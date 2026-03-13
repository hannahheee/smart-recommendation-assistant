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
