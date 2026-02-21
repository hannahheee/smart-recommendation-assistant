package cn.net.susan.sra.domain;

import java.util.List;

public class RecommendationResponse {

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

