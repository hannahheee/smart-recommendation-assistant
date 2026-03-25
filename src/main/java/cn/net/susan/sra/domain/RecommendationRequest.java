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
 * 获取 Scene
 *
 * @return 返回值
 */
    public String getScene() {
        return scene;
    }

/**
 * 设置 Scene
 *
 * @param scene 参数
 */
    public void setScene(String scene) {
        this.scene = scene;
    }

/**
 * 获取 Query
 *
 * @return 返回值
 */
    public String getQuery() {
        return query;
    }

/**
 * 设置 Query
 *
 * @param query 参数
 */
    public void setQuery(String query) {
        this.query = query;
    }
}
