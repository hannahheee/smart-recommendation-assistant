package cn.net.susan.sra.client.dto;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class OrderProductCommentViewDTO {
    private Long productId;
    private String productName;
    private String model;
    private BigDecimal price;
    private String coverUrl;
    private String commentContent;
    private Integer rating;
    private Boolean hasComment;
}
