package cn.net.susan.sra.domain;

import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import java.util.List;

/**
 * 助手聊天响应
 * 返回回答内容、推荐建议、推荐商品列表以及可选的购物车信息
 */
public class SendMessageResponse {
    /**
     * 助手回答文本
     */
    private String answer;

    /**
     * 对话引导建议（用于前端快捷输入）
     */
    private List<String> suggestions;

    /**
     * 推荐商品列表
     */
    private List<ProductRecommendationItem> products;

    /**
     * 当前购物车信息（可选）
     */
    private ShoppingCartBuyDTO cart;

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

    public ShoppingCartBuyDTO getCart() {
        return cart;
    }

    public void setCart(ShoppingCartBuyDTO cart) {
        this.cart = cart;
    }
}
