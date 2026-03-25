package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
/**
 * 领域对象：OrderSubmitRequest
 */

public class OrderSubmitRequest {

    private Long userId;

    @NotEmpty
    private List<String> cartItemIds;

/**
 * 获取 UserId
 *
 * @return 返回值
 */
    public Long getUserId() {
        return userId;
    }

/**
 * 设置 UserId
 *
 * @param userId 参数
 */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

/**
 * 获取 CartItemIds
 *
 * @return 返回值
 */
    public List<String> getCartItemIds() {
        return cartItemIds;
    }

/**
 * 设置 CartItemIds
 *
 * @param cartItemIds 参数
 */
    public void setCartItemIds(List<String> cartItemIds) {
        this.cartItemIds = cartItemIds;
    }
}
