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

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getSpec() {
        return spec;
    }

    public void setSpec(String spec) {
        this.spec = spec;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public boolean isInStock() {
        return inStock;
    }

    public void setInStock(boolean inStock) {
        this.inStock = inStock;
    }

    public Integer getRemainQuantity() {
        return remainQuantity;
    }

    public void setRemainQuantity(Integer remainQuantity) {
        this.remainQuantity = remainQuantity;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public void setCoverUrl(String coverUrl) {
        this.coverUrl = coverUrl;
    }

    public Integer getSaleCount() {
        return saleCount;
    }

    public void setSaleCount(Integer saleCount) {
        this.saleCount = saleCount;
    }
}
