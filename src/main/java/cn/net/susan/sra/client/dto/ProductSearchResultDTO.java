package cn.net.susan.sra.client.dto;

import lombok.Data;

@Data
public class ProductSearchResultDTO {
    private Long id;
    private Long categoryId;
    private String name;
    private String model;
    private Integer quantity;
    private Integer remainQuantity;
    private String originalPrice;
    private String price;
    private String cover;
    private Integer productType;
    private String saleQuantity;
    private String commentCount;
    private String positiveRating;
    private String totalAmount;
}
