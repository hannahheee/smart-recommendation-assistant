package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotBlank;

/**
 * 加入购物车请求
 * 接收来自前端的购物车加入参数
 */
public class CartAddRequest {
    /**
     * 用户ID（字符串形式，避免前端精度丢失）
     */
    @NotBlank
    private String userId;

    /**
     * 商品ID（字符串形式，可包含业务前缀，例如：P1001）
     */
    @NotBlank
    private String productId;

    /**
     * 加入数量（为空时由后端使用默认值）
     */
    private Integer quantity;

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
