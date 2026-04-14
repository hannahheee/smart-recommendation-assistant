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

    private Integer budgetMinYuan;

    private Integer budgetMaxYuan;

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

/**
 * 获取 MessageCount
 *
 * @return 返回值
 */
    public int getMessageCount() {
        return messageCount;
    }

/**
 * 设置 MessageCount
 *
 * @param messageCount 参数
 */
    public void setMessageCount(int messageCount) {
        this.messageCount = messageCount;
    }

/**
 * 获取 LastRecommendedProducts
 *
 * @return 返回值
 */
    public List<ChatRecommendedProduct> getLastRecommendedProducts() {
        return lastRecommendedProducts;
    }

/**
 * 设置 LastRecommendedProducts
 *
 * @param lastRecommendedProducts 参数
 */
    public void setLastRecommendedProducts(List<ChatRecommendedProduct> lastRecommendedProducts) {
        this.lastRecommendedProducts = lastRecommendedProducts;
    }

    public Integer getBudgetMinYuan() {
        return budgetMinYuan;
    }

    public void setBudgetMinYuan(Integer budgetMinYuan) {
        this.budgetMinYuan = budgetMinYuan;
    }

    public Integer getBudgetMaxYuan() {
        return budgetMaxYuan;
    }

    public void setBudgetMaxYuan(Integer budgetMaxYuan) {
        this.budgetMaxYuan = budgetMaxYuan;
    }
}
