package cn.net.susan.sra.client.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class ProductDTO {
    private Long id;
    private Long productGroupId;
    private Long categoryId;
    private String categoryName;
    private Long brandId;
    private String brandName;
    private Long unitId;
    private String unitName;
    private String name;
    private String model;
    private String hash;
    private Integer quantity;
    private Integer remainQuantity;
    private Integer stock;
    private BigDecimal price;
    private String coverUrl;
    private Boolean isNew;
    private String attributeValueIds;
    private List<String> cover;
    private List<String> swiper;
    private String detail;
    private Long delId;
    private Integer saleCount;
}
