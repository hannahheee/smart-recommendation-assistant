package cn.net.susan.sra.client.dto;

import lombok.Data;

@Data
public class OrderItemEvaluateDTO {
    private Long orderItemId;
    private Long productId;
    private Integer rating;
    private Integer type;
    private String content;
}
