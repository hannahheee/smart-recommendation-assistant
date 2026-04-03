package cn.net.susan.sra.domain;

/**
 * 对话推荐商品快照
 * 记录一次对话中推荐给用户的商品信息，用于后续意图识别（例如“第一个商品”）
 */
public class ChatRecommendedProduct {
    /**
     * 商品ID（字符串形式，可能包含业务前缀）
     */
    private String productId;

    /**
     * 推荐商品标题
     */
    private String title;

    /**
     * 获取 ProductId
     *
     * @return 返回值
     */
    public String getProductId() {
        return productId;
    }

    /**
     * 设置 ProductId
     *
     * @param productId 参数
     */
    public void setProductId(String productId) {
        this.productId = productId;
    }

    /**
     * 获取 Title
     *
     * @return 返回值
     */
    public String getTitle() {
        return title;
    }

    /**
     * 设置 Title
     *
     * @param title 参数
     */
    public void setTitle(String title) {
        this.title = title;
    }
}
