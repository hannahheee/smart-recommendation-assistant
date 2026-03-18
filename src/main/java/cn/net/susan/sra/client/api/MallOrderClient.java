package cn.net.susan.sra.client.api;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "mall-order-api", contextId = "orderFeignClient", path = "/api/order")
public interface MallOrderClient {

    @PostMapping("/v1/mobile/trade/submit")
    Object submit(@RequestBody Object body);

    @PostMapping("/v1/mobile/trade/confirm")
    Object confirm(@RequestBody Object body);

    @GetMapping("/v1/mobile/trade/my/es")
    Object listOrders(@RequestParam("page") Integer page, @RequestParam("size") Integer size);
}
