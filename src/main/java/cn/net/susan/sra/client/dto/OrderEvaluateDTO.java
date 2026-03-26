package cn.net.susan.sra.client.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class OrderEvaluateDTO {
    private String tradeCode;
    @NotEmpty(message = "商品评价列表不能为空")
    private List<OrderEvaluateProductItemDTO> productCommentList;
    private Integer logisticsScore;
    private Integer serviceScore;
    private List<OrderItemEvaluateDTO> items;
}
