package cn.net.susan.sra.domain;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 更新购物车条目数量请求
 * 接收来自前端的数量变更参数
 */
public class CartUpdateQuantityRequest {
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

    /**
     * 目标数量
     */
    @NotNull
    @Min(1)
    private Integer quantity;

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

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
