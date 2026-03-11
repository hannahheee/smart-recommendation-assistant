package cn.net.susan.sra.domain;

import java.util.List;

public class SendMessageResponse {
    private String answer;
    private List<String> suggestions;
    private List<ProductRecommendationItem> products;

    public SendMessageResponse() {
    }

    public SendMessageResponse(String answer, List<String> suggestions) {
        this.answer = answer;
        this.suggestions = suggestions;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public List<String> getSuggestions() {
        return suggestions;
    }

    public void setSuggestions(List<String> suggestions) {
        this.suggestions = suggestions;
    }

    public List<ProductRecommendationItem> getProducts() {
        return products;
    }

    public void setProducts(List<ProductRecommendationItem> products) {
        this.products = products;
    }
}
