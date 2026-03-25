package cn.net.susan.sra.client.api;

import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartConditionDTO;
import cn.net.susan.sra.client.dto.ShoppingCartDTO;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "mall-product-api", contextId = "shoppingCartFeignClient")
/**
 * 上游接口客户端：MallShoppingCartClient
 */
public interface MallShoppingCartClient {

    @PostMapping("/v1/shoppingCart/addShoppingCart")
    Object addShoppingCart(@RequestBody ShoppingCartDTO shoppingCartDTO);

    @PostMapping("/v1/shoppingCart/updateShoppingCart")
    Object updateShoppingCart(@RequestBody ShoppingCartDTO shoppingCartDTO);

    @PostMapping("/v1/shoppingCart/updateShoppingCartNum")
    Object updateShoppingCartNum(@RequestBody ShoppingCartDTO shoppingCartDTO);

    @PostMapping("/v1/shoppingCart/deleteShoppingCart")
    Object deleteShoppingCart(@RequestBody List<Long> ids);

    @PostMapping("/v1/shoppingCart/delShoppingCart")
    Object delShoppingCart(@RequestBody List<Long> ids);

    @PostMapping("/v1/shoppingCart/getShoppingCartProduct")
    Object getShoppingCartProduct(@RequestBody ShoppingCartConditionDTO shoppingCartConditionDTO);
}
