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

/**
 * 执行 SendMessageResponse
 */
    public SendMessageResponse() {
    }

/**
 * 执行 SendMessageResponse
 *
 * @param answer 参数
 * @param suggestions 参数
 */
    public SendMessageResponse(String answer, List<String> suggestions) {
        this.answer = answer;
        this.suggestions = suggestions;
    }

/**
 * 获取 Answer
 *
 * @return 返回值
 */
    public String getAnswer() {
        return answer;
    }

/**
 * 设置 Answer
 *
 * @param answer 参数
 */
    public void setAnswer(String answer) {
        this.answer = answer;
    }

/**
 * 获取 Suggestions
 *
 * @return 返回值
 */
    public List<String> getSuggestions() {
        return suggestions;
    }

/**
 * 设置 Suggestions
 *
 * @param suggestions 参数
 */
    public void setSuggestions(List<String> suggestions) {
        this.suggestions = suggestions;
    }

/**
 * 获取 Products
 *
 * @return 返回值
 */
    public List<ProductRecommendationItem> getProducts() {
        return products;
    }

/**
 * 设置 Products
 *
 * @param products 参数
 */
    public void setProducts(List<ProductRecommendationItem> products) {
        this.products = products;
    }

/**
 * 获取 Cart
 *
 * @return 返回值
 */
    public ShoppingCartBuyDTO getCart() {
        return cart;
    }

/**
 * 设置 Cart
 *
 * @param cart 参数
 */
    public void setCart(ShoppingCartBuyDTO cart) {
        this.cart = cart;
    }
}
