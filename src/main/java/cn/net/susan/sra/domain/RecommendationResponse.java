package cn.net.susan.sra.domain;

import java.util.List;

/**
 * 推荐响应
 * 返回推荐的商品列表
 */
public class RecommendationResponse {

    /**
     * 推荐结果列表
     */
    private List<ProductRecommendationItem> items;

/**
 * 执行 RecommendationResponse
 */
    public RecommendationResponse() {
    }

/**
 * 执行 RecommendationResponse
 *
 * @param items 参数
 */
    public RecommendationResponse(List<ProductRecommendationItem> items) {
        this.items = items;
    }

/**
 * 获取 Items
 *
 * @return 返回值
 */
    public List<ProductRecommendationItem> getItems() {
        return items;
    }

/**
 * 设置 Items
 *
 * @param items 参数
 */
    public void setItems(List<ProductRecommendationItem> items) {
        this.items = items;
    }
}
