package cn.net.susan.sra.client.dto;

import java.util.List;
import lombok.Data;

@Data
public class MallOrderConfirmDTO {
    private List<Item> items;
    private List<Long> couponIds;

    @Data
    public static class Item {
        private Long shoppingCartId;
    }
}
