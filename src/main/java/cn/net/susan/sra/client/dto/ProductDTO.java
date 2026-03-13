package cn.net.susan.sra.client.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

/**
 * 商品基础信息DTO
 * 由商品服务返回，包含商品基础属性与展示信息
 */
@Data
public class ProductDTO {
    /**
     * 商品ID
     */
    private Long id;

    /**
     * 商品组ID
     */
    private Long productGroupId;

    /**
     * 分类ID
     */
    private Long categoryId;

    /**
     * 分类名称
     */
    private String categoryName;

    /**
     * 品牌ID
     */
    private Long brandId;

    /**
     * 品牌名称
     */
    private String brandName;

    /**
     * 单位ID
     */
    private Long unitId;

    /**
     * 单位名称
     */
    private String unitName;

    /**
     * 商品名称
     */
    private String name;

    /**
     * 型号
     */
    private String model;

    /**
     * 唯一标识/哈希（由上游系统定义）
     */
    private String hash;

    /**
     * 总库存
     */
    private Integer quantity;

    /**
     * 可售库存
     */
    private Integer remainQuantity;

    /**
     * 当前库存（字段语义由上游系统定义）
     */
    private Integer stock;

    /**
     * 价格
     */
    private BigDecimal price;

    /**
     * 封面图URL
     */
    private String coverUrl;

    /**
     * 是否新品
     */
    private Boolean isNew;

    /**
     * 属性值ID集合（字符串形式，由上游系统定义）
     */
    private String attributeValueIds;

    /**
     * 封面图列表
     */
    private List<String> cover;

    /**
     * 轮播图列表
     */
    private List<String> swiper;

    /**
     * 商品详情描述
     */
    private String detail;

    /**
     * 删除标记ID（字段语义由上游系统定义）
     */
    private Long delId;

    /**
     * 销量
     */
    private Integer saleCount;
}
