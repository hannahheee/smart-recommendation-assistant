package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallOrderClient;
import cn.net.susan.sra.client.dto.OrderEvaluateDTO;
import cn.net.susan.sra.client.dto.OrderEvaluateProductItemDTO;
import cn.net.susan.sra.client.dto.MallOrderConfirmDTO;
import cn.net.susan.sra.client.dto.MallOrderSubmitDTO;
import cn.net.susan.sra.client.dto.OrderReturnApplyDTO;
import cn.net.susan.sra.client.dto.MallTradeCodeDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.exception.BusinessException;
import cn.net.susan.sra.util.ClientResponseResolver;
import cn.net.susan.sra.util.AssertUtil;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 业务服务：OrderService
 */
@Service
@Slf4j
public class OrderService {
    private static final String AFTER_SALE_ONLY_REFUND = "ONLY_REFUND";
    private static final String AFTER_SALE_RETURN_REFUND = "RETURN_REFUND";

    private final ObjectMapper objectMapper;
    private final MallOrderClient mallOrderClient;

    /**
     * 执行 OrderService
     *
     * @param mallOrderClient 参数
     * @param objectMapper    参数
     */
    public OrderService(MallOrderClient mallOrderClient, ObjectMapper objectMapper) {
        this.mallOrderClient = mallOrderClient;
        this.objectMapper = objectMapper;
    }

    /**
     * 执行 submitOrder
     *
     * @param userId      参数
     * @param cartItemIds 参数
     * @return 返回值
     */
    public ApiResponse<String> submitOrder(Long userId, List<String> cartItemIds) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        List<String> ids = normalizeIdList(cartItemIds);
        AssertUtil.notEmpty(ids, HttpStatus.OK, "EMPTY_CART_SELECTION", "未选择要下单的购物车商品");

        try {
            MallOrderConfirmDTO confirmRequest = buildConfirmOrderRequest(ids);
            Object confirmRaw = mallOrderClient.confirm(confirmRequest);
            ApiResponse<Object> confirmResp = toApiResponse(confirmRaw, "ORDER_CONFIRM_FAILED", "订单确认失败", false);
            boolean confirmOk = confirmResp != null && confirmResp.isSuccess();
            AssertUtil.isTrue(confirmOk, HttpStatus.OK, "ORDER_CONFIRM_FAILED", "订单确认失败（订单服务不可用或接口不匹配）");

            MallOrderSubmitDTO submitRequest = buildSubmitRequestFromConfirmData(confirmResp.getData(), ids);
            AssertUtil.notNull(submitRequest, HttpStatus.OK, "ORDER_CONFIRM_FAILED", "订单确认失败（确认数据缺失）");
            ApiResponse<String> resp = submitOrderToRemote(userId, submitRequest);
            boolean submitOk = resp != null && resp.isSuccess();
            AssertUtil.isTrue(submitOk, HttpStatus.OK, "ORDER_SUBMIT_FAILED", "提交订单失败，请稍后重试");
            log.info("order.api.submit success, userId={}", userId);
            return resp;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.debug("order.api.submit failed, userId={}, err={}", userId, e.toString());
            log.warn("order.api.submit failed, userId={}", userId);
            AssertUtil.fail(HttpStatus.OK, "ORDER_SUBMIT_FAILED", "提交订单失败，请稍后重试");
            return null;
        }
    }

    /**
     * 执行 confirmOrder
     *
     * @param userId      参数
     * @param cartItemIds 参数
     * @return 返回值
     */
    public ApiResponse<Object> confirmOrder(Long userId, List<String> cartItemIds) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        List<String> ids = normalizeIdList(cartItemIds);
        AssertUtil.notEmpty(ids, HttpStatus.OK, "EMPTY_CART_SELECTION", "未选择要确认的购物车商品");
        MallOrderConfirmDTO confirmRequest = buildConfirmOrderRequest(ids);
        return ClientResponseResolver.call(
                log,
                "order.api.confirm",
                userId,
                () -> mallOrderClient.confirm(confirmRequest),
                raw -> toApiResponse(raw, "ORDER_CONFIRM_FAILED", "订单确认失败", false),
                "ORDER_CONFIRM_FAILED",
                "订单确认失败（订单服务不可用或接口不匹配）"
        );
    }

    /**
     * 查询Orders
     *
     * @param userId   参数
     * @param pageNo   参数
     * @param pageSize 参数
     * @return 返回值
     */
    public ApiResponse<Object> queryOrders(Long userId, Integer pageNo, Integer pageSize) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        int pn = pageNo == null ? 1 : Math.max(pageNo, 1);
        int ps = pageSize == null ? 20 : Math.min(Math.max(pageSize, 1), 100);
        return ClientResponseResolver.call(
                log,
                "order.api.query",
                userId,
                () -> mallOrderClient.listOrders(pn, ps),
                raw -> toApiResponse(raw, "ORDER_QUERY_FAILED", "查询订单失败", true),
                "ORDER_QUERY_FAILED",
                "查询订单失败（订单服务不可用或接口不匹配）"
        );
    }

    /**
     * 执行 cancelOrder
     *
     * @param userId    参数
     * @param orderCode 参数
     * @return 返回值
     */
    public ApiResponse<Object> cancelOrder(Long userId, String orderCode) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        String code = orderCode == null ? "" : orderCode.trim();
        AssertUtil.hasText(code, HttpStatus.OK, "INVALID_ORDER_CODE", "订单号不能为空");
        MallTradeCodeDTO payload = new MallTradeCodeDTO();
        payload.setTradeCode(code);
        return ClientResponseResolver.call(
                log,
                "order.api.cancel",
                userId,
                () -> mallOrderClient.cancel(payload),
                raw -> toApiResponse(raw, "ORDER_CANCEL_FAILED", "取消订单失败", true),
                resp -> {
                    String message = resp != null ? resp.getMessage() : null;
                    String m = message != null ? message.trim() : "";
                    return m.isEmpty() ? null : ApiResponse.fail("ORDER_CANCEL_FAILED", m);
                },
                "ORDER_CANCEL_FAILED",
                "取消订单失败（订单服务不可用或接口不匹配）"
        );
    }

    /**
     * 执行 receiveOrder
     *
     * @param userId    参数
     * @param orderCode 参数
     * @return 返回值
     */
    public ApiResponse<Object> receiveOrder(Long userId, String orderCode) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        String code = orderCode == null ? "" : orderCode.trim();
        AssertUtil.hasText(code, HttpStatus.OK, "INVALID_ORDER_CODE", "订单号不能为空");
        MallTradeCodeDTO payload = new MallTradeCodeDTO();
        payload.setTradeCode(code);
        return ClientResponseResolver.call(
                log,
                "order.api.receive",
                userId,
                () -> mallOrderClient.confirmReceive(payload),
                raw -> toApiResponse(raw, "ORDER_RECEIVE_FAILED", "确认收货失败", true),
                resp -> {
                    String message = resp != null ? resp.getMessage() : null;
                    String m = message != null ? message.trim() : "";
                    return m.isEmpty() ? null : ApiResponse.fail("ORDER_RECEIVE_FAILED", m);
                },
                "ORDER_RECEIVE_FAILED",
                "确认收货失败（订单服务不可用或接口不匹配）"
        );
    }

    /**
     * 执行 applyAfterSale
     *
     * @param userId    参数
     * @param orderCode 参数
     * @param reason    参数
     * @return 返回值
     */
    public ApiResponse<Object> applyAfterSale(Long userId, String orderCode, String reason) {
        return applyAfterSale(userId, orderCode, reason, null);
    }

    public ApiResponse<Object> applyAfterSale(Long userId, String orderCode, String reason, String afterSaleType) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        String code = orderCode == null ? "" : orderCode.trim();
        AssertUtil.hasText(code, HttpStatus.OK, "INVALID_ORDER_CODE", "订单号不能为空");
        String r = reason == null ? "" : reason.trim();
        String normalizedType = normalizeAfterSaleType(afterSaleType);
        String normalizedReason = r.isEmpty()
                ? (AFTER_SALE_ONLY_REFUND.equals(normalizedType) ? "用户发起仅退款申请" : "用户发起退货退款申请")
                : r;
        OrderReturnApplyDTO returnApplyPayload = new OrderReturnApplyDTO();
        returnApplyPayload.setTradeCode(code);
        returnApplyPayload.setTradeItemId(null);
        returnApplyPayload.setRefundType(AFTER_SALE_RETURN_REFUND.equals(normalizedType) ? 2 : 1);
        returnApplyPayload.setImages(List.of());
        returnApplyPayload.setContent(normalizedReason);

        ApiResponse<Object> response = applyAfterSaleCall(userId, () -> mallOrderClient.applyReturnByTrade(returnApplyPayload));
        if (response != null) {
            return response;
        }
        return ApiResponse.fail("AFTER_SALE_APPLY_FAILED", "申请售后失败");
    }

    /**
     * 执行 submitOrderReview
     *
     * @param userId      参数
     * @param orderCode   参数
     * @param score       参数
     * @param content     参数
     * @param anonymous   参数
     * @param images      参数
     * @param itemReviews 参数
     * @return 返回值
     */
    public ApiResponse<Object> submitOrderReview(
            Long userId,
            String orderCode,
            Integer score,
            String content,
            Boolean anonymous,
            List<String> images,
            List<OrderEvaluateProductItemDTO> itemReviews
    ) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        String code = orderCode == null ? "" : orderCode.trim();
        AssertUtil.hasText(code, HttpStatus.OK, "INVALID_ORDER_CODE", "订单号不能为空");
        AssertUtil.notNull(score, HttpStatus.OK, "INVALID_REVIEW_SCORE", "评分不能为空");
        AssertUtil.isTrue(score >= 1 && score <= 5, HttpStatus.OK, "INVALID_REVIEW_SCORE", "评分必须在1~5之间");
        String normalizedContent = content == null ? "" : content.trim();
        if (normalizedContent.isEmpty()) {
            normalizedContent = "商品符合预期，整体满意。";
        }
        boolean anonymousValue = anonymous != null && anonymous;
        List<OrderEvaluateProductItemDTO> rawDetails = itemReviews == null ? List.of() : itemReviews;
        List<OrderEvaluateProductItemDTO> productCommentList = new ArrayList<>();
        for (OrderEvaluateProductItemDTO detail : rawDetails) {
            if (detail == null) {
                continue;
            }
            String productId = detail.getProductId() == null ? "" : detail.getProductId().trim();
            if (productId.isEmpty()) {
                continue;
            }
            Integer itemScore = detail.getRating();
            int normalizedScore = itemScore == null ? score : Math.max(1, Math.min(5, itemScore));
            String itemContent = detail.getContent() == null ? "" : detail.getContent().trim();
            String normalizedItemContent = itemContent.isEmpty() ? normalizedContent : itemContent;

            OrderEvaluateProductItemDTO comment = new OrderEvaluateProductItemDTO();
            comment.setProductId(productId);
            comment.setRating(normalizedScore);
            comment.setContent(normalizedItemContent);
            comment.setImages(detail.getImages() == null ? List.of() : detail.getImages());
            comment.setIsAnonymous(detail.getIsAnonymous() != null ? detail.getIsAnonymous() : anonymousValue);
            productCommentList.add(comment);
        }
        AssertUtil.notEmpty(productCommentList, HttpStatus.OK, "INVALID_REVIEW_ITEMS", "商品评价列表不能为空");
        OrderEvaluateDTO payload = new OrderEvaluateDTO();
        payload.setTradeCode(code);
        payload.setProductCommentList(productCommentList);
        payload.setLogisticsScore(score);
        payload.setServiceScore(score);
        return submitOrderReviewCall(userId, () -> mallOrderClient.evaluate(payload));
    }

    public ApiResponse<Object> viewOrderReview(Long userId, String orderCode) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        String code = orderCode == null ? "" : orderCode.trim();
        AssertUtil.hasText(code, HttpStatus.OK, "INVALID_ORDER_CODE", "订单号不能为空");
        return ClientResponseResolver.call(
                log,
                "order.api.evaluate.query",
                userId,
                () -> queryOrderReviewRaw(code),
                raw -> toApiResponse(raw, "ORDER_REVIEW_QUERY_FAILED", "查看评价失败", true),
                "ORDER_REVIEW_QUERY_FAILED",
                "查看评价失败（订单服务不可用或接口不匹配）"
        );
    }

    private Object queryOrderReviewRaw(String code) {
        try {
            return mallOrderClient.getProductCommentByTradeCode(code);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private ApiResponse<Object> applyAfterSaleCall(Long userId, java.util.function.Supplier<Object> remoteCall) {
        return ClientResponseResolver.call(
                log,
                "order.api.after_sale.apply",
                userId,
                remoteCall,
                raw -> toApiResponse(raw, "AFTER_SALE_APPLY_FAILED", "退货退款申请失败", true),
                resp -> {
                    String message = resp != null ? resp.getMessage() : null;
                    String m = message != null ? message.trim() : "";
                    return m.isEmpty() ? null : ApiResponse.fail("AFTER_SALE_APPLY_FAILED", m);
                },
                "AFTER_SALE_APPLY_FAILED",
                "退货退款申请失败（订单服务不可用或接口不匹配）"
        );
    }

    private String normalizeAfterSaleType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return AFTER_SALE_RETURN_REFUND;
        }
        String t = rawType.trim().toUpperCase();
        if (AFTER_SALE_ONLY_REFUND.equals(t) || "REFUND_ONLY".equals(t) || "ONLY".equals(t)) {
            return AFTER_SALE_ONLY_REFUND;
        }
        if (AFTER_SALE_RETURN_REFUND.equals(t)
                || "RETURN_AND_REFUND".equals(t)
                || "RETURN".equals(t)
                || "RETURN_GOODS_REFUND".equals(t)) {
            return AFTER_SALE_RETURN_REFUND;
        }
        if (Arrays.asList("仅退款", "只退款", "退款不退货").contains(rawType.trim())) {
            return AFTER_SALE_ONLY_REFUND;
        }
        return AFTER_SALE_RETURN_REFUND;
    }

    private ApiResponse<Object> submitOrderReviewCall(Long userId, java.util.function.Supplier<Object> remoteCall) {
        return ClientResponseResolver.call(
                log,
                "order.api.evaluate",
                userId,
                remoteCall,
                raw -> toApiResponse(raw, "ORDER_REVIEW_SUBMIT_FAILED", "提交评价失败", true),
                resp -> {
                    String message = resp != null ? resp.getMessage() : null;
                    String m = message != null ? message.trim() : "";
                    return m.isEmpty() ? null : ApiResponse.fail("ORDER_REVIEW_SUBMIT_FAILED", m);
                },
                "ORDER_REVIEW_SUBMIT_FAILED",
                "提交评价失败（订单服务不可用或接口不匹配）"
        );
    }

    /**
     * 执行 markOrderPaid
     *
     * @param userId     参数
     * @param orderCode  参数
     * @param payChannel 参数
     * @return 返回值
     */
    public ApiResponse<Object> markOrderPaid(Long userId, String orderCode, String payChannel) {
        AssertUtil.notNull(userId, HttpStatus.OK, "INVALID_USER_ID", "用户ID不合法");
        String code = orderCode == null ? "" : orderCode.trim();
        AssertUtil.hasText(code, HttpStatus.OK, "INVALID_ORDER_CODE", "订单号不能为空");
        String channel = payChannel == null ? "" : payChannel.trim();
        if (channel.isEmpty()) {
            channel = "alipay";
        }
        Map<String, Object> data = Map.of(
                "tradeCode", code,
                "payChannel", channel,
                "statusName", "已支付"
        );
        log.info("order.pay.mock.success accepted, userId={}", userId);
        return ApiResponse.ok(data);
    }

    private ApiResponse<String> submitOrderToRemote(Long userId, MallOrderSubmitDTO request) {
        return ClientResponseResolver.call(
                log,
                "order.api.submit",
                userId,
                () -> mallOrderClient.submit(request),
                raw -> toSubmitOrderResponse(raw, "ORDER_SUBMIT_FAILED", "提交订单失败，请稍后重试"),
                "ORDER_SUBMIT_FAILED",
                "提交订单失败，请稍后重试"
        );
    }

    private MallOrderSubmitDTO buildSubmitRequestFromConfirmData(Object confirmData, List<String> cartItemIds) {
        Map<String, Object> root = toStringObjectMap(confirmData);
        Map<String, Object> submitDto = root != null ? toStringObjectMap(root.get("orderSubmitDTO")) : null;
        Map<String, Object> submitBasis = submitDto != null ? submitDto : root;

        MallOrderSubmitDTO req = new MallOrderSubmitDTO();
        if (submitBasis != null) {
            String tradeCode = firstNonBlankString(submitBasis, List.of("tradeCode"));
            if (tradeCode == null) {
                tradeCode = firstNonBlankString(root, List.of("tradeCode", "token", "confirmToken", "tradeToken"));
            }
            req.setTradeCode(tradeCode);

            Long addressId = firstNonNullLong(submitBasis, List.of("deliveryAddressId"));
            if (addressId == null) {
                addressId = resolveDeliveryAddressId(root);
            }
            req.setDeliveryAddressId(addressId);

            String remark = firstNonBlankString(submitBasis, List.of("remark"));
            if (remark == null) {
                remark = firstNonBlankString(root, List.of("remark"));
            }
            req.setRemark(remark != null ? remark : "");
        } else {
            req.setRemark("");
        }
        req.setItems(buildSettlementItemsFromCartIds(cartItemIds, root));
        return req;
    }

    private MallOrderConfirmDTO buildConfirmOrderRequest(List<String> cartItemIds) {
        List<String> ids = normalizeIdList(cartItemIds);
        List<MallOrderConfirmDTO.Item> items = new ArrayList<>();
        for (String id : ids) {
            Long cartId = parseLong(id);
            if (cartId == null) {
                continue;
            }
            MallOrderConfirmDTO.Item item = new MallOrderConfirmDTO.Item();
            item.setShoppingCartId(cartId);
            items.add(item);
        }
        MallOrderConfirmDTO req = new MallOrderConfirmDTO();
        req.setItems(items);
        req.setCouponIds(List.of());
        return req;
    }

    private Long resolveDeliveryAddressId(Map<String, Object> data) {
        Long direct = firstNonNullLong(data, List.of("deliveryAddressId"));
        if (direct != null) {
            return direct;
        }
        Map<String, Object> defaultAddr = toStringObjectMap(data != null ? data.get("defaultAddress") : null);
        Long fromDefault = firstNonNullLong(defaultAddr, List.of("id", "deliveryAddressId", "addressId"));
        if (fromDefault != null) {
            return fromDefault;
        }
        Object listRaw = data != null ? data.get("addressList") : null;
        if (!(listRaw instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        Map<String, Object> first = toStringObjectMap(list.get(0));
        return firstNonNullLong(first, List.of("id", "deliveryAddressId", "addressId"));
    }

    private List<MallOrderSubmitDTO.Item> buildSettlementItemsFromCartIds(List<String> cartItemIds, Map<String, Object> confirmData) {
        List<String> ids = normalizeIdList(cartItemIds);
        List<MallOrderSubmitDTO.Item> items = new ArrayList<>();
        for (String id : ids) {
            Long cartId = parseLong(id);
            if (cartId == null) {
                continue;
            }
            Long couponId = resolveCouponIdForCart(confirmData, cartId);
            MallOrderSubmitDTO.Item it = new MallOrderSubmitDTO.Item();
            it.setShoppingCartId(cartId);
            it.setCouponId(couponId);
            items.add(it);
        }
        return items;
    }

    private Long resolveCouponIdForCart(Map<String, Object> root, Long cartId) {
        if (root == null || cartId == null) {
            return null;
        }
        Object itemsRaw = root.get("items");
        if (itemsRaw instanceof List<?> list) {
            for (Object o : list) {
                Map<String, Object> m = toStringObjectMap(o);
                if (m == null) {
                    continue;
                }
                Long id = firstNonNullLong(m, List.of("shoppingCartId", "id", "cartItemId", "cartId"));
                if (id != null && id.equals(cartId)) {
                    Long couponId = firstNonNullLong(m, List.of("couponId"));
                    if (couponId != null) {
                        return couponId;
                    }
                }
            }
        }
        Long direct = firstNonNullLong(root, List.of("couponId"));
        if (direct != null) {
            return direct;
        }
        Object couponIds = root.get("couponIds");
        if (couponIds instanceof List<?> ids && ids.size() == 1) {
            return parseLong(ids.get(0) != null ? String.valueOf(ids.get(0)) : null);
        }
        return null;
    }

    private String firstNonBlankString(Map<String, Object> map, List<String> keys) {
        if (map == null || keys == null) {
            return null;
        }
        for (String k : keys) {
            Object v = map.get(k);
            if (v == null) {
                continue;
            }
            String s = String.valueOf(v).trim();
            if (!s.isEmpty()) {
                return s;
            }
        }
        return null;
    }

    private Long firstNonNullLong(Map<String, Object> map, List<String> keys) {
        if (map == null || keys == null) {
            return null;
        }
        for (String k : keys) {
            Object v = map.get(k);
            if (v == null) {
                continue;
            }
            Long n = parseLong(String.valueOf(v));
            if (n != null) {
                return n;
            }
        }
        return null;
    }

    private Map<String, Object> toStringObjectMap(Object o) {
        if (o == null) {
            return null;
        }
        TypeReference<Map<String, Object>> typeRef = new TypeReference<>() {
        };
        if (o instanceof Map<?, ?>) {
            try {
                return objectMapper.convertValue(o, typeRef);
            } catch (Exception e) {
                return null;
            }
        }
        try {
            return objectMapper.convertValue(o, typeRef);
        } catch (Exception e) {
            return null;
        }
    }

    private Long parseLong(String s) {
        if (s == null) {
            return null;
        }
        String v = s.trim();
        if (v.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(v);
        } catch (Exception e) {
            return null;
        }
    }

    private ApiResponse<String> toSubmitOrderResponse(Object raw, String defaultCode, String defaultMessage) {
        return ClientResponseResolver.orderSubmit(raw, objectMapper, defaultCode, defaultMessage);
    }

    private ApiResponse<Object> toApiResponse(Object raw, String defaultCode, String defaultMessage, boolean treatEmptyAsSuccess) {
        return ClientResponseResolver.generic(raw, objectMapper, defaultCode, defaultMessage, treatEmptyAsSuccess);
    }

    private List<String> normalizeIdList(List<String> idRaws) {
        if (idRaws == null || idRaws.isEmpty()) {
            return List.of();
        }
        List<String> ids = new ArrayList<>();
        for (String s : idRaws) {
            if (s == null) {
                continue;
            }
            String v = s.trim();
            if (v.isEmpty()) {
                continue;
            }
            ids.add(v);
        }
        return ids;
    }
}
