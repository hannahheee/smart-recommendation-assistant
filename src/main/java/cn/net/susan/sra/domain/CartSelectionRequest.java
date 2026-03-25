package cn.net.susan.sra.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 购物车勾选请求
 *
 * 用于在会话中记录“本次下单/结算”所选择的购物车条目ID集合。
 *
 * @author 苏三 该项目是知识星球：java突击队 的内部项目
 * @date 2026-03-24
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CartSelectionRequest {

    @NotNull
    private List<String> cartItemIds;

    public List<String> getCartItemIds() {
        return cartItemIds;
    }

    public void setCartItemIds(List<String> cartItemIds) {
        this.cartItemIds = cartItemIds;
    }
}
