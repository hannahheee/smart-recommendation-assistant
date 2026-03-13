package cn.net.susan.sra.client.dto;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 购物车聚合DTO
 * 购物车查询接口的聚合结果，包含分组条目与金额汇总
 */
@Data
public class ShoppingCartBuyDTO {
    /**
     * 分组后的购物车条目列表
     */
    private List<CouponGroupProductDTO> couponGroupProductWebEntityList;

    /**
     * 商品总金额
     */
    private BigDecimal totalMoney = BigDecimal.ZERO;

    /**
     * 应付金额
     */
    private BigDecimal finalMoney = BigDecimal.ZERO;

    /**
     * 优惠金额
     */
    private BigDecimal subtractMoney = BigDecimal.ZERO;
}
