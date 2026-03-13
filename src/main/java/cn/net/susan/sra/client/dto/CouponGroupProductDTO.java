package cn.net.susan.sra.client.dto;

import java.util.List;
import lombok.Data;

/**
 * 优惠分组下的购物车商品分组DTO
 * 表示购物车返回结构中的一个商品分组节点
 */
@Data
public class CouponGroupProductDTO {
    /**
     * 当前分组下的购物车条目列表
     */
    private List<ShoppingCartProductDTO> shoppingCartList;
}
