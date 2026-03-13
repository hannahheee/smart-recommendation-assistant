package cn.net.susan.sra.client.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 商品搜索条件DTO
 * 用于分页检索商品列表或从ES检索商品
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductSearchConditionDTO extends RequestPageEntity {
    /**
     * 分类ID
     */
    private Long categoryId;

    /**
     * 品牌ID
     */
    private Long brandId;

    /**
     * 单位ID
     */
    private Long unitId;

    /**
     * 关键词
     */
    private String keyword;

    /**
     * 商品类型（字段语义由上游系统定义）
     */
    private Integer type;
}
