package cn.net.susan.sra.client.dto;

import lombok.Data;

/**
 * 商品搜索结果DTO
 * 用于承载搜索接口返回的商品摘要信息
 */
@Data
public class ProductSearchResultDTO {
    /**
     * 商品ID
     */
    private Long id;

    /**
     * 分类ID
     */
    private Long categoryId;

    /**
     * 商品名称
     */
    private String name;

    /**
     * 型号
     */
    private String model;

    /**
     * 总库存
     */
    private Integer quantity;

    /**
     * 可售库存
     */
    private Integer remainQuantity;

    /**
     * 原价（字符串形式，由上游系统定义）
     */
    private String originalPrice;

    /**
     * 价格（字符串形式，由上游系统定义）
     */
    private String price;

    /**
     * 封面图
     */
    private String cover;

    /**
     * 商品类型（字段语义由上游系统定义）
     */
    private Integer productType;

    /**
     * 销量（字符串形式，由上游系统定义）
     */
    private String saleQuantity;

    /**
     * 评论数（字符串形式，由上游系统定义）
     */
    private String commentCount;

    /**
     * 好评率（字符串形式，由上游系统定义）
     */
    private String positiveRating;

    /**
     * 总金额（字符串形式，由上游系统定义）
     */
    private String totalAmount;
}
