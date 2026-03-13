package cn.net.susan.sra.client.dto;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 购物车查询/操作条件DTO
 * 用于购物车服务的查询、更新、删除等接口入参
 */
@Data
public class ShoppingCartConditionDTO {
    /**
     * 条目ID列表（用于批量条件）
     */
    private List<Long> idList;

    /**
     * 条目ID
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
     * 数量
     */
    private Integer quantity;

    /**
     * 单价
     */
    private BigDecimal price;

    /**
     * 总金额
     */
    private BigDecimal totalAmount;

    /**
     * 创建人ID
     */
    private Long createUserId;

    /**
     * 创建人名称
     */
    private String createUserName;

    /**
     * 更新人ID
     */
    private Long updateUserId;

    /**
     * 更新人名称
     */
    private String updateUserName;

    /**
     * 删除标记（字段语义由上游系统定义）
     */
    private Integer isDel;
}
