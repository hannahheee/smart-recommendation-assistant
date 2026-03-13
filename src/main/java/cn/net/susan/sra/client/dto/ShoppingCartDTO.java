package cn.net.susan.sra.client.dto;

import java.math.BigDecimal;
import lombok.Data;

/**
 * 购物车条目DTO
 * 用于购物车服务的新增/更新条目入参
 */
@Data
public class ShoppingCartDTO {
    /**
     * 购物车条目ID
     */
    private Long id;

    /**
     * 商品ID
     */
    private Long productId;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 购买数量
     */
    private Integer quantity;

    /**
     * 总金额
     */
    private BigDecimal totalAmount;
}
