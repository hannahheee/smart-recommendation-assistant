package cn.net.susan.sra.client.dto;

import java.util.List;
import lombok.Data;

@Data
/**
 * 上游接口 DTO：MallOrderSubmitRequest
 */
public class MallOrderSubmitRequest {
    private String tradeCode;
    private Long deliveryAddressId;
    private String remark;
    private List<Item> items;

    @Data
    public static class Item {
        private Long shoppingCartId;
        private Long couponId;
    }
}

