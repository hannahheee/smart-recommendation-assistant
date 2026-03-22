package cn.net.susan.sra.client.api;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    @PostMapping("/v1/mobile/trade/cancel")
    Object cancel(@RequestBody Object body);

    @PostMapping("/v1/mobile/trade/close")
    Object close(@RequestBody Object body);

    @PostMapping("/v1/mobile/trade/cancel/{code}")
    Object cancelByCode(@PathVariable("code") String code);

    @PostMapping("/v1/mobile/trade/close/{code}")
    Object closeByCode(@PathVariable("code") String code);

    @PostMapping("/v1/mobile/trade/receive")
    Object receive(@RequestBody Object body);

    @PostMapping("/v1/mobile/trade/confirmReceive")
    Object confirmReceive(@RequestBody Object body);

    @PostMapping("/v1/mobile/trade/receive/{code}")
    Object receiveByCode(@PathVariable("code") String code);

    @PostMapping("/v1/mobile/trade/confirmReceive/{code}")
    Object confirmReceiveByCode(@PathVariable("code") String code);
}
