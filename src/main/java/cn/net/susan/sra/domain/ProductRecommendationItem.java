package cn.net.susan.sra.domain;

import java.math.BigDecimal;

/**
 * 推荐商品条目
 * 描述推荐给用户的单个商品信息以及推荐理由
 */
public class ProductRecommendationItem {

    /**
     * 商品ID（字符串形式，避免前端精度丢失）
     */
    private String productId;

    /**
     * 商品标题
     */
    private String title;

    /**
     * 推荐理由
     */
    private String reason;

    /**
     * 规格信息
     */
    private String spec;

    /**
     * 品牌信息
     */
    private String brand;

    /**
     * 展示价格
     */
    private BigDecimal price;

    /**
     * 是否有库存
     */
    private boolean inStock;

    /**
     * 可售库存数量
     */
    private Integer remainQuantity;

    /**
     * 商品封面图URL
     */
    private String coverUrl;

    /**
     * 销量
     */
    private Integer saleCount;

    /**
     * 获取 ProductId
     *
     * @return 返回值
     */
    public String getProductId() {
        return productId;
    }

    /**
     * 设置 ProductId
     *
     * @param productId 参数
     */
    public void setProductId(String productId) {
        this.productId = productId;
    }

    /**
     * 获取 Title
     *
     * @return 返回值
     */
    public String getTitle() {
        return title;
    }

    /**
     * 设置 Title
     *
     * @param title 参数
     */
    public void setTitle(String title) {
        this.title = title;
    }

    /**
     * 获取 Reason
     *
     * @return 返回值
     */
    public String getReason() {
        return reason;
    }

    /**
     * 设置 Reason
     *
     * @param reason 参数
     */
    public void setReason(String reason) {
        this.reason = reason;
    }

    /**
     * 获取 Spec
     *
     * @return 返回值
     */
    public String getSpec() {
        return spec;
    }

    /**
     * 设置 Spec
     *
     * @param spec 参数
     */
    public void setSpec(String spec) {
        this.spec = spec;
    }

    /**
     * 获取 Brand
     *
     * @return 返回值
     */
    public String getBrand() {
        return brand;
    }

    /**
     * 设置 Brand
     *
     * @param brand 参数
     */
    public void setBrand(String brand) {
        this.brand = brand;
    }

    /**
     * 获取 Price
     *
     * @return 返回值
     */
    public BigDecimal getPrice() {
        return price;
    }

    /**
     * 设置 Price
     *
     * @param price 参数
     */
    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    /**
     * 判断是否 InStock
     *
     * @return 返回值
     */
    public boolean isInStock() {
        return inStock;
    }

    /**
     * 设置 InStock
     *
     * @param inStock 参数
     */
    public void setInStock(boolean inStock) {
        this.inStock = inStock;
    }

    /**
     * 获取 RemainQuantity
     *
     * @return 返回值
     */
    public Integer getRemainQuantity() {
        return remainQuantity;
    }

    /**
     * 设置 RemainQuantity
     *
     * @param remainQuantity 参数
     */
    public void setRemainQuantity(Integer remainQuantity) {
        this.remainQuantity = remainQuantity;
    }

    /**
     * 获取 CoverUrl
     *
     * @return 返回值
     */
    public String getCoverUrl() {
        return coverUrl;
    }

    /**
     * 设置 CoverUrl
     *
     * @param coverUrl 参数
     */
    public void setCoverUrl(String coverUrl) {
        this.coverUrl = coverUrl;
    }

    /**
     * 获取 SaleCount
     *
     * @return 返回值
     */
    public Integer getSaleCount() {
        return saleCount;
    }

    /**
     * 设置 SaleCount
     *
     * @param saleCount 参数
     */
    public void setSaleCount(Integer saleCount) {
        this.saleCount = saleCount;
    }
}
