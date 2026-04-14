package cn.net.susan.sra.memory;

import cn.net.susan.sra.domain.ChatRecommendedProduct;
import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("chat_sessions")
public class ChatSessionDocument {

    @Id
    private String id;

    @Indexed
    private String userId;

    private String title;

    private Instant createdAt;

    @Indexed
    private Instant updatedAt;

    private Instant lastMessageAt;

    private int messageCount;

    private List<ChatRecommendedProduct> lastRecommendedProducts;

    private Integer budgetMinYuan;

    private Integer budgetMaxYuan;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Instant getLastMessageAt() {
        return lastMessageAt;
    }

    public void setLastMessageAt(Instant lastMessageAt) {
        this.lastMessageAt = lastMessageAt;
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
