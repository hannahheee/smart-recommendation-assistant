package cn.net.susan.sra.client.api;

import cn.net.susan.sra.client.dto.MallOrderConfirmDTO;
import cn.net.susan.sra.client.dto.OrderEvaluateDTO;
import cn.net.susan.sra.client.dto.MallOrderSubmitDTO;
import cn.net.susan.sra.client.dto.OrderReturnApplyDTO;
import cn.net.susan.sra.client.dto.MallTradeCodeDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 上游接口客户端：MallOrderClient
 * 对接商城订单域接口，负责订单提交流程、订单状态流转、售后申请与评价相关能力。
 */
@FeignClient(name = "mall-order-api", contextId = "orderFeignClient", path = "/api/order")

public interface MallOrderClient {
    /**
     * 提交订单。
     *
     * @param body 下单请求参数
     * @return 上游响应
     */
    @PostMapping("/v1/mobile/trade/submit")
    Object submit(@RequestBody MallOrderSubmitDTO body);

    /**
     * 订单确认（用于生成提交订单所需数据）。
     *
     * @param body 订单确认请求参数
     * @return 上游响应
     */
    @PostMapping("/v1/mobile/trade/confirm")
    Object confirm(@RequestBody MallOrderConfirmDTO body);

    /**
     * 分页查询当前用户订单列表。
     *
     * @param page 页码
     * @param size 每页条数
     * @return 上游响应
     */
    @GetMapping("/v1/mobile/trade/my/es")
    Object listOrders(@RequestParam("page") Integer page, @RequestParam("size") Integer size);

    /**
     * 取消订单。
     *
     * @param body 订单标识参数
     * @return 上游响应
     */
    @PostMapping("/v1/mobile/trade/cancel")
    Object cancel(@RequestBody MallTradeCodeDTO body);

    /**
     * 关闭订单。
     *
     * @param body 订单标识参数
     * @return 上游响应
     */
    @PostMapping("/v1/mobile/trade/close")
    Object close(@RequestBody MallTradeCodeDTO body);

    /**
     * 确认收货（兼容接口）。
     *
     * @param body 订单标识参数
     * @return 上游响应
     */
    @PostMapping("/v1/mobile/trade/confirmReceive")
    Object confirmReceive(@RequestBody MallTradeCodeDTO body);

    /**
     * 提交退货申请。
     *
     * @param body 退货申请参数
     * @return 上游响应
     */
    @PostMapping("/v1/mobile/trade/return/apply")
    Object applyReturnByTrade(@RequestBody OrderReturnApplyDTO body);

    /**
     * 提交订单评价。
     *
     * @param body 评价参数
     * @return 上游响应
     */
    @PostMapping("/v1/mobile/trade/evaluate")
    Object evaluate(@RequestBody OrderEvaluateDTO body);

    /**
     * 根据订单号查询订单评价。
     *
     * @param code 订单号
     * @return 上游响应
     */
    @GetMapping("/v1/mobile/trade/getProductCommentByTradeCode/{code}")
    Object getProductCommentByTradeCode(@PathVariable("code") String code);
}
