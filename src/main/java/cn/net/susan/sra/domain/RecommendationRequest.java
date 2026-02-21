package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotBlank;

public class RecommendationRequest {

    private String userId;

    @NotBlank
    private String scene;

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

