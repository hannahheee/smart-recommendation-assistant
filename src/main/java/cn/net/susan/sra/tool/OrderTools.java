package cn.net.susan.sra.tool;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.client.dto.OrderEvaluateProductItemDTO;
import cn.net.susan.sra.service.CartSelectionService;
import cn.net.susan.sra.service.OrderService;

import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * 工具函数：OrderTools
 */
@Component
@Slf4j
public class OrderTools {

    private final OrderService orderService;
    private final CartSelectionService cartSelectionService;

    /**
     * 执行 OrderTools
     *
     * @param orderService         参数
     * @param cartSelectionService 参数
     */
    public OrderTools(OrderService orderService, CartSelectionService cartSelectionService) {
        this.orderService = orderService;
        this.cartSelectionService = cartSelectionService;
    }

    /**
     * 执行 submitOrderFromSelectedCartItemsDetailed
     *
     * @param userId 参数
     * @return 返回值
     */
    @Tool(description = "根据购物车选中商品提交订单。参数：userId。返回 ApiResponse：success、code、message、data(订单号或订单ID)。")
    public ApiResponse<String> submitOrderFromSelectedCartItemsDetailed(Long userId) {
        List<String> selected = cartSelectionService.getSelection(userId);
        if (selected == null || selected.isEmpty()) {
            return ApiResponse.fail("EMPTY_CART_SELECTION", "你还没有选择要下单的购物车商品，请先在购物车页面勾选");
        }
        ApiResponse<String> resp = orderService.submitOrder(userId, selected);
        if (resp != null && resp.isSuccess()) {
            cartSelectionService.clearSelection(userId);
        }
        return resp;
    }

    /**
     * 执行 submitOrderDetailed
     *
     * @param userId      参数
     * @param cartItemIds 参数
     * @return 返回值
     */
    @Tool(description = "根据购物车条目ID列表提交订单。参数：userId、cartItemIds。返回 ApiResponse：success、code、message、data(订单号或订单ID)。")
    public ApiResponse<String> submitOrderDetailed(Long userId, List<String> cartItemIds) {
        ApiResponse<String> resp = orderService.submitOrder(userId, cartItemIds);
        if (resp != null && resp.isSuccess()) {
            cartSelectionService.clearSelection(userId);
        }
        return resp;
    }

    /**
     * 查询MyOrdersDetailed
     *
     * @param userId   参数
     * @param pageNo   参数
     * @param pageSize 参数
     * @return 返回值
     */
    @Tool(description = "查询我的订单。参数：userId、pageNo、pageSize。返回 ApiResponse：success、code、message、data(订单列表/分页数据)。")
    public ApiResponse<Object> queryMyOrdersDetailed(Long userId, Integer pageNo, Integer pageSize) {
        return orderService.queryOrders(userId, pageNo, pageSize);
    }

    /**
     * 执行 cancelOrderDetailed
     *
     * @param userId    参数
     * @param orderCode 参数
     * @return 返回值
     */
    @Tool(description = "取消订单。参数：userId、orderCode。返回 ApiResponse：success、code、message、data(取消结果)。")
    public ApiResponse<Object> cancelOrderDetailed(Long userId, String orderCode) {
        return orderService.cancelOrder(userId, orderCode);
    }

    /**
     * 执行 receiveOrderDetailed
     *
     * @param userId    参数
     * @param orderCode 参数
     * @return 返回值
     */
    @Tool(description = "确认收货。参数：userId、orderCode。返回 ApiResponse：success、code、message、data(确认收货结果)。")
    public ApiResponse<Object> receiveOrderDetailed(Long userId, String orderCode) {
        return orderService.receiveOrder(userId, orderCode);
    }

    /**
     * 执行 applyAfterSaleDetailed
     *
     * @param userId    参数
     * @param orderCode 参数
     * @param reason    参数
     * @return 返回值
     */
    @Tool(description = "申请售后。参数：userId、orderCode、afterSaleType(ONLY_REFUND仅退款/RETURN_REFUND退货退款)、reason。返回 ApiResponse：success、code、message、data(申请结果)。")
    public ApiResponse<Object> applyAfterSaleDetailed(Long userId, String orderCode, String afterSaleType, String reason) {
        return orderService.applyAfterSale(userId, orderCode, reason, afterSaleType);
    }

    /**
     * 执行 submitOrderReviewDetailed
     *
     * @param userId      参数
     * @param orderCode   参数
     * @param score       参数
     * @param content     参数
     * @param anonymous   参数
     * @param itemReviews 参数
     * @return 返回值
     */
    @Tool(description = "提交订单商品评价。参数：userId、orderCode、score(1~5)、content、anonymous、itemReviews。返回 ApiResponse：success、code、message、data(评价结果)。")
    public ApiResponse<Object> submitOrderReviewDetailed(
            Long userId,
            String orderCode,
            Integer score,
            String content,
            Boolean anonymous,
            List<OrderEvaluateProductItemDTO> itemReviews
    ) {
        return orderService.submitOrderReview(userId, orderCode, score, content, anonymous, List.of(), itemReviews);
    }

    @Tool(description = "检查订单是否符合退货条件。参数：userId、orderCode、reasonType(QUALITY_ISSUE/USER_REASON等)。返回 ApiResponse：success、code、message、data(true/false)。")
    public ApiResponse<Object> checkOrderEligibleForReturnDetailed(Long userId, String orderCode, String reasonType) {
        boolean isQualityIssue = reasonType != null && reasonType.trim().equalsIgnoreCase("QUALITY_ISSUE");
        String code = orderCode == null ? "" : orderCode.trim();
        if (code.isEmpty()) {
            return ApiResponse.fail("INVALID_ORDER_CODE", "订单号不能为空");
        }
        if (isQualityIssue) {
            return ApiResponse.ok(Boolean.TRUE);
        }
        return ApiResponse.ok(Boolean.FALSE);
    }

    @Tool(description = "提交退货申请。参数：userId、orderCode、type(QUALITY_ISSUE/USER_REASON等)、desc。返回 ApiResponse：success、code、message、data(申请结果)。")
    public ApiResponse<Object> submitReturnRequestDetailed(Long userId, String orderCode, String type, String desc) {
        String reason = desc == null ? "" : desc.trim();
        String afterSaleType = "RETURN_REFUND";
        if (type != null && type.trim().equalsIgnoreCase("ONLY_REFUND")) {
            afterSaleType = "ONLY_REFUND";
        }
        return orderService.applyAfterSale(userId, orderCode, reason.isEmpty() ? "用户发起退货申请" : reason, afterSaleType);
    }
}
