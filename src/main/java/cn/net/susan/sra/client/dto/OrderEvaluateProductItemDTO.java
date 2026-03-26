package cn.net.susan.sra.client.dto;

import java.util.List;
import lombok.Data;

@Data
public class OrderEvaluateProductItemDTO {
    private String productId;
    private Integer rating;
    private String content;
    private List<String> images;
    private Boolean isAnonymous;
}
