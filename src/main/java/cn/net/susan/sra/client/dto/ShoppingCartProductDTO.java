package cn.net.susan.sra.client.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

/**
 * 购物车商品明细DTO
 * 购物车查询接口返回的条目明细，包含商品信息与金额信息
 */
@Data
public class ShoppingCartProductDTO {
    /**
     * 唯一标识（由上游系统定义）
     */
    private String uuid;

    /**
     * 购物车条目ID
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /**
     * 商品ID
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long productId;

    /**
     * 用户ID
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long userId;

    /**
     * 用户名称
     */
    private String userName;

    /**
     * 商品名称
     */
    private String productName;

    /**
     * 型号
     */
    private String model;

    /**
     * 标价
     */
    private BigDecimal price;

    /**
     * 成交价/实付单价
     */
    private BigDecimal payPrice;

    /**
     * 商品封面图
     */
    private String cover;

    /**
     * 购买数量
     */
    private Integer quantity;

    /**
     * 库存
     */
    private Integer stock;

    /**
     * 总金额
     */
    private BigDecimal totalAmount;

    /**
     * 实付金额
     */
    private BigDecimal payAmount;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 是否选中
     */
    private boolean checked;
}
