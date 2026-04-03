package cn.net.susan.sra.memory;

import java.time.Instant;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 内存存储组件：ChatHistoryEntryDocument
 */
@Document("chat_history_entries")
public class ChatHistoryEntryDocument {

    @Id
    private String id;

    @Indexed
    private String sessionId;

    private String userId;

    private String role;

    private String kind;

    private String text;

    private Map<String, Object> payload;

    @Indexed
    private Instant createdAt;

    /**
     * 获取 Id
     *
     * @return 返回值
     */
    public String getId() {
        return id;
    }

    /**
     * 设置 Id
     *
     * @param id 参数
     */
    public void setId(String id) {
        this.id = id;
    }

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

    /**
     * 获取 Role
     *
     * @return 返回值
     */
    public String getRole() {
        return role;
    }

    /**
     * 设置 Role
     *
     * @param role 参数
     */
    public void setRole(String role) {
        this.role = role;
    }

    /**
     * 获取 Kind
     *
     * @return 返回值
     */
    public String getKind() {
        return kind;
    }

    /**
     * 设置 Kind
     *
     * @param kind 参数
     */
    public void setKind(String kind) {
        this.kind = kind;
    }

    /**
     * 获取 Text
     *
     * @return 返回值
     */
    public String getText() {
        return text;
    }

    /**
     * 设置 Text
     *
     * @param text 参数
     */
    public void setText(String text) {
        this.text = text;
    }

    /**
     * 获取 Payload
     *
     * @return 返回值
     */
    public Map<String, Object> getPayload() {
        return payload;
    }

    /**
     * 设置 Payload
     *
     * @param payload 参数
     */
    public void setPayload(Map<String, Object> payload) {
        this.payload = payload;
    }

    /**
     * 获取 CreatedAt
     *
     * @return 返回值
     */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置 CreatedAt
     *
     * @param createdAt 参数
     */
    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}

