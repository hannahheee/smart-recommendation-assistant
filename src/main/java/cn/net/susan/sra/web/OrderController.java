package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.OrderSubmitRequest;
import cn.net.susan.sra.client.dto.OrderOperateDTO;
import cn.net.susan.sra.service.OrderService;
import cn.net.susan.sra.util.AssertUtil;
import cn.net.susan.sra.user.UserContextHolder;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * 订单相关接口
 */
@RestController
@RequestMapping("/api/order")
public class OrderController {

    private final OrderService orderService;

    /**
     * 执行 OrderController
     *
     * @param orderService 参数
     */
    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * 执行 submit
     *
     * @param request 参数
     * @return 返回值
     */
    @PostMapping("/submit")
    public ApiResponse<String> submit(@Valid @RequestBody OrderSubmitRequest request) {
        return orderService.submitOrder(UserContextHolder.getUserId(), request.getCartItemIds());
    }

    /**
     * 执行 confirm
     *
     * @param request 参数
     * @return 返回值
     */
    @PostMapping("/confirm")
    public ApiResponse<Object> confirm(@Valid @RequestBody OrderSubmitRequest request) {
        return orderService.confirmOrder(UserContextHolder.getUserId(), request.getCartItemIds());
    }

    /**
     * 执行 cancel
     *
     * @param req 参数
     * @return 返回值
     */
    @PostMapping("/cancel")
    public ApiResponse<Object> cancel(@Valid @RequestBody OrderOperateDTO req) {
        String tradeCode = req != null ? req.getTradeCode() : null;
        AssertUtil.hasText(tradeCode, HttpStatus.OK, "INVALID_TRADE_CODE", "订单编码不能为空");
        return orderService.cancelOrder(UserContextHolder.getUserId(), tradeCode);
    }

    /**
     * 执行 receive
     *
     * @param req 参数
     * @return 返回值
     */
    @PostMapping("/receive")
    public ApiResponse<Object> receive(@Valid @RequestBody OrderOperateDTO req) {
        String tradeCode = req != null ? req.getTradeCode() : null;
        AssertUtil.hasText(tradeCode, HttpStatus.OK, "INVALID_TRADE_CODE", "订单编码不能为空");
        return orderService.receiveOrder(UserContextHolder.getUserId(), tradeCode);
    }

    /**
     * 执行 applyAfterSale
     *
     * @param req 参数
     * @return 返回值
     */
    @PostMapping("/afterSale/apply")
    public ApiResponse<Object> applyAfterSale(@Valid @RequestBody OrderOperateDTO req) {
        String tradeCode = req != null ? req.getTradeCode() : null;
        AssertUtil.hasText(tradeCode, HttpStatus.OK, "INVALID_TRADE_CODE", "订单编码不能为空");
        String reason = req != null ? req.getReason() : null;
        String afterSaleType = req != null ? req.getAfterSaleType() : null;
        return orderService.applyAfterSale(UserContextHolder.getUserId(), tradeCode, reason, afterSaleType);
    }

    /**
     * 执行 submitReview
     *
     * @param req 参数
     * @return 返回值
     */
    @PostMapping("/review/submit")
    public ApiResponse<Object> submitReview(@Valid @RequestBody OrderOperateDTO req) {
        String tradeCode = req != null ? req.getTradeCode() : null;
        AssertUtil.hasText(tradeCode, HttpStatus.OK, "INVALID_TRADE_CODE", "订单编码不能为空");
        Integer score = req != null ? req.getScore() : null;
        AssertUtil.notNull(score, HttpStatus.OK, "INVALID_REVIEW_SCORE", "评分不能为空");
        return orderService.submitOrderReview(
                UserContextHolder.getUserId(),
                tradeCode,
                score,
                req.getContent(),
                req.getAnonymous(),
                req.getImages(),
                req.getItemReviews()
        );
    }

    @PostMapping("/review/view")
    public ApiResponse<Object> viewReview(@Valid @RequestBody OrderOperateDTO req) {
        String tradeCode = req != null ? req.getTradeCode() : null;
        AssertUtil.hasText(tradeCode, HttpStatus.OK, "INVALID_TRADE_CODE", "订单编码不能为空");
        return orderService.viewOrderReview(UserContextHolder.getUserId(), tradeCode);
    }

    /**
     * 执行 mockPaySuccess
     *
     * @param req 参数
     * @return 返回值
     */
    @PostMapping("/pay/mockSuccess")
    public ApiResponse<Object> mockPaySuccess(@Valid @RequestBody OrderOperateDTO req) {
        String tradeCode = req != null ? req.getTradeCode() : null;
        AssertUtil.hasText(tradeCode, HttpStatus.OK, "INVALID_TRADE_CODE", "订单编码不能为空");
        String payChannel = req != null ? req.getPayChannel() : null;
        return orderService.markOrderPaid(UserContextHolder.getUserId(), tradeCode, payChannel);
    }
}
