package cn.net.susan.sra.client.dto;

import java.util.List;
import lombok.Data;

@Data
/**
 * 上游接口 DTO：MallOrderConfirmRequest
 */
public class MallOrderConfirmRequest {
    private List<Item> items;
    private List<Long> couponIds;

    @Data
    public static class Item {
        private Long shoppingCartId;
    }
}

