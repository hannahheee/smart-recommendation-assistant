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

    public RecommendationResponse() {
    }

    public RecommendationResponse(List<ProductRecommendationItem> items) {
        this.items = items;
    }

    public List<ProductRecommendationItem> getItems() {
        return items;
    }

    public void setItems(List<ProductRecommendationItem> items) {
        this.items = items;
    }
}
