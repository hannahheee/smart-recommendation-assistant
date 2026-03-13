package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotBlank;

/**
 * 删除购物车条目请求
 * 接收来自前端的删除操作参数
 */
public class CartDeleteItemRequest {
    /**
     * 用户ID（字符串形式，避免前端精度丢失）
     */
    @NotBlank
    private String userId;

    /**
     * 购物车条目ID（字符串形式，避免前端精度丢失）
     */
    @NotBlank
    private String cartItemId;

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getCartItemId() {
        return cartItemId;
    }

    public void setCartItemId(String cartItemId) {
        this.cartItemId = cartItemId;
    }
}
