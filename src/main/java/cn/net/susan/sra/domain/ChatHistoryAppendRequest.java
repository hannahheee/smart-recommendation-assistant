package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.Map;
/**
 * 聊天历史追加请求
 *
 * 用于将客户端侧已展示的对话内容回写到服务端，支持文本与结构化 payload 两种形式。
 *
 * @author 苏三 该项目是知识星球：java突击队 的内部项目
 * @date 2026-03-24
 */
public class ChatHistoryAppendRequest {

    private String clientEntryId;

    @NotBlank
    private String sessionId;

    @NotBlank
    private String role;

    @NotBlank
    private String kind;

    private String text;

    private Map<String, Object> payload;

    private Instant createdAt;

    public String getClientEntryId() {
        return clientEntryId;
    }

    public void setClientEntryId(String clientEntryId) {
        this.clientEntryId = clientEntryId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public void setPayload(Map<String, Object> payload) {
        this.payload = payload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
