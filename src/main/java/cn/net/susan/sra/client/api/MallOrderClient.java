package cn.net.susan.sra.client.api;

import cn.net.susan.sra.client.dto.MallOrderConfirmRequest;
import cn.net.susan.sra.client.dto.OrderEvaluateDTO;
import cn.net.susan.sra.client.dto.MallOrderSubmitRequest;
import cn.net.susan.sra.client.dto.MallTradeCodeRequest;
import java.util.Map;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "mall-order-api", contextId = "orderFeignClient", path = "/api/order")
/**
 * 上游接口客户端：MallOrderClient
 */
public interface MallOrderClient {

    @PostMapping("/v1/mobile/trade/submit")
    Object submit(@RequestBody MallOrderSubmitRequest body);

    @PostMapping("/v1/mobile/trade/confirm")
    Object confirm(@RequestBody MallOrderConfirmRequest body);

    @GetMapping("/v1/mobile/trade/my/es")
    Object listOrders(@RequestParam("page") Integer page, @RequestParam("size") Integer size);

    @PostMapping("/v1/mobile/trade/cancel")
    Object cancel(@RequestBody MallTradeCodeRequest body);

    @PostMapping("/v1/mobile/trade/close")
    Object close(@RequestBody MallTradeCodeRequest body);

    @PostMapping("/v1/mobile/trade/cancel/{code}")
    Object cancelByCode(@PathVariable("code") String code);

    @PostMapping("/v1/mobile/trade/close/{code}")
    Object closeByCode(@PathVariable("code") String code);

    @PostMapping("/v1/mobile/trade/receive")
    Object receive(@RequestBody MallTradeCodeRequest body);

    @PostMapping("/v1/mobile/trade/confirmReceive")
    Object confirmReceive(@RequestBody MallTradeCodeRequest body);

    @PostMapping("/v1/mobile/trade/receive/{code}")
    Object receiveByCode(@PathVariable("code") String code);

    @PostMapping("/v1/mobile/trade/confirmReceive/{code}")
    Object confirmReceiveByCode(@PathVariable("code") String code);

    @PostMapping("/v1/mobile/trade/returnRefund/apply")
    Object applyReturnRefundByTrade(@RequestBody Map<String, Object> body);

    @PostMapping("/v1/mobile/returnRefund/apply")
    Object applyReturnRefund(@RequestBody Map<String, Object> body);

    @PostMapping("/v1/mobile/afterSale/returnRefund/apply")
    Object applyReturnRefundByAfterSale(@RequestBody Map<String, Object> body);

    @PostMapping("/v1/mobile/trade/evaluate")
    Object evaluate(@RequestBody OrderEvaluateDTO body);
}
