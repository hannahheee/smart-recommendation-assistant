package cn.net.susan.sra.client.dto;

import java.util.List;
import lombok.Data;

@Data
public class MallOrderSubmitDTO {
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
