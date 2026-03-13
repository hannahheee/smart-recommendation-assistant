package cn.net.susan.sra.domain;

import java.time.Instant;
import java.util.List;

/**
 * 聊天会话实体
 * 保存会话基础信息以及最近一次推荐商品列表
 */
public class ChatSession {
    /**
     * 会话ID
     */
    private String sessionId;

    /**
     * 会话创建时间
     */
    private Instant createdAt;

    /**
     * 会话内消息计数
     */
    private int messageCount;

    /**
     * 最近一次推荐商品列表（用于“第N个商品”等意图解析）
     */
    private List<ChatRecommendedProduct> lastRecommendedProducts;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public int getMessageCount() {
        return messageCount;
    }

    public void setMessageCount(int messageCount) {
        this.messageCount = messageCount;
    }

    public List<ChatRecommendedProduct> getLastRecommendedProducts() {
        return lastRecommendedProducts;
    }

    public void setLastRecommendedProducts(List<ChatRecommendedProduct> lastRecommendedProducts) {
        this.lastRecommendedProducts = lastRecommendedProducts;
    }
}
