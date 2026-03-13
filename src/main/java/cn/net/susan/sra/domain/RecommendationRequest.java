package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotBlank;

/**
 * 推荐请求
 * 用于触发商品推荐（按场景与检索关键词生成推荐列表）
 */
public class RecommendationRequest {

    /**
     * 用户ID（可选，字符串形式）
     */
    private String userId;

    /**
     * 推荐场景（例如：首页、搜索页、详情页）
     */
    @NotBlank
    private String scene;

    /**
     * 查询关键词/用户意图描述
     */
    @NotBlank
    private String query;

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getScene() {
        return scene;
    }

    public void setScene(String scene) {
        this.scene = scene;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }
}
