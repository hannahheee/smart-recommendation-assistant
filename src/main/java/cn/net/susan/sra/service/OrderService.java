package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallOrderClient;
import cn.net.susan.sra.domain.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class OrderService {

    private final ObjectMapper objectMapper;
    private final MallOrderClient mallOrderClient;

    public OrderService(MallOrderClient mallOrderClient, ObjectMapper objectMapper) {
        this.mallOrderClient = mallOrderClient;
        this.objectMapper = objectMapper;
    }

    public ApiResponse<String> submitOrder(Long userId, List<String> cartItemIds) {
        long startNs = System.nanoTime();
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        List<String> ids = normalizeIdList(cartItemIds);
        if (ids.isEmpty()) {
            return ApiResponse.fail("EMPTY_CART_SELECTION", "未选择要下单的购物车商品");
        }

        List<Map<String, Object>> bodies = List.of(
                buildConfirmOrderRequest(ids),
                Map.of("userId", userId, "cartItemIds", ids),
                Map.of("userId", userId, "shoppingCartIds", ids),
                Map.of("userId", userId, "ids", ids),
                Map.of("userId", userId, "cartIds", ids),
                Map.of("cartItemIds", ids),
                Map.of("ids", ids)
        );
        for (Map<String, Object> body : bodies) {
            try {
                Object confirmRaw = mallOrderClient.confirm(body);
                ApiResponse<Object> confirmResp = toApiResponse(confirmRaw, "ORDER_CONFIRM_FAILED", "订单确认失败", false);
                if (confirmResp == null || !confirmResp.isSuccess()) {
                    continue;
                }
                Object submitBody = extractSubmitBodyFromConfirmData(confirmResp.getData(), userId, ids);
                ApiResponse<String> resp = submitOrderByPayload(submitBody);
                if (resp != null && resp.isSuccess()) {
                    log.info("order.api.submit success, userId={}, costMs={}",
                            userId, (System.nanoTime() - startNs) / 1_000_000);
                    return resp;
                }
            } catch (Exception e) {
                log.debug("order.api.submit attempt failed, userId={}, err={}", userId, e.toString());
            }
        }
        log.warn("order.api.submit failed, userId={}, costMs={}",
                userId, (System.nanoTime() - startNs) / 1_000_000);
        return ApiResponse.fail("ORDER_SUBMIT_FAILED", "提交订单失败，请稍后重试");
    }

    public ApiResponse<Object> confirmOrder(Long userId, List<String> cartItemIds) {
        long startNs = System.nanoTime();
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        List<String> ids = normalizeIdList(cartItemIds);
        if (ids.isEmpty()) {
            return ApiResponse.fail("EMPTY_CART_SELECTION", "未选择要确认的购物车商品");
        }

        List<Map<String, Object>> bodies = List.of(
                buildConfirmOrderRequest(ids),
                Map.of("userId", userId, "cartItemIds", ids),
                Map.of("userId", userId, "shoppingCartIds", ids),
                Map.of("userId", userId, "ids", ids),
                Map.of("userId", userId, "cartIds", ids),
                Map.of("cartItemIds", ids),
                Map.of("ids", ids)
        );
        for (Map<String, Object> body : bodies) {
            try {
                Object raw = mallOrderClient.confirm(body);
                ApiResponse<Object> resp = toApiResponse(raw, "ORDER_CONFIRM_FAILED", "订单确认失败", false);
                if (resp != null && resp.isSuccess()) {
                    log.info("order.api.confirm success, userId={}, costMs={}",
                            userId, (System.nanoTime() - startNs) / 1_000_000);
                    return resp;
                }
            } catch (Exception e) {
                log.debug("order.api.confirm attempt failed, userId={}, err={}", userId, e.toString());
            }
        }
        log.warn("order.api.confirm failed, userId={}, costMs={}",
                userId, (System.nanoTime() - startNs) / 1_000_000);
        return ApiResponse.fail("ORDER_CONFIRM_FAILED", "订单确认失败（订单服务不可用或接口不匹配）");
    }

    public ApiResponse<Object> queryOrders(Long userId, Integer pageNo, Integer pageSize) {
        long startNs = System.nanoTime();
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        int pn = pageNo == null ? 1 : Math.max(pageNo, 1);
        int ps = pageSize == null ? 20 : Math.min(Math.max(pageSize, 1), 100);
        try {
            Object raw = mallOrderClient.listOrders(pn, ps);
            ApiResponse<Object> resp = toApiResponse(raw, "ORDER_QUERY_FAILED", "查询订单失败", true);
            if (resp != null && resp.isSuccess()) {
                log.info("order.api.query success, userId={}, costMs={}",
                        userId, (System.nanoTime() - startNs) / 1_000_000);
                return resp;
            }
        } catch (Exception e) {
            log.debug("order.api.query failed, userId={}, err={}", userId, e.toString());
        }
        log.warn("order.api.query failed, userId={}, costMs={}",
                userId, (System.nanoTime() - startNs) / 1_000_000);
        return ApiResponse.fail("ORDER_QUERY_FAILED", "查询订单失败（订单服务不可用或接口不匹配）");
    }

    public ApiResponse<Object> cancelOrder(Long userId, String orderCode) {
        long startNs = System.nanoTime();
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        String code = orderCode == null ? "" : orderCode.trim();
        if (code.isEmpty()) {
            return ApiResponse.fail("INVALID_ORDER_CODE", "订单号不能为空");
        }
        try {
            Object raw = mallOrderClient.cancel(Map.of("tradeCode", code));
            ApiResponse<Object> resp = toApiResponse(raw, "ORDER_CANCEL_FAILED", "取消订单失败", true);
            if (resp != null && resp.isSuccess()) {
                log.info("order.api.cancel success, userId={}, costMs={}",
                        userId, (System.nanoTime() - startNs) / 1_000_000);
                return resp;
            }
            if (resp != null && resp.getMessage() != null && !resp.getMessage().trim().isEmpty()) {
                return ApiResponse.fail("ORDER_CANCEL_FAILED", resp.getMessage().trim());
            }
        } catch (Exception e) {
            log.debug("order.api.cancel failed, userId={}, err={}", userId, e.toString());
        }

        log.warn("order.api.cancel failed, userId={}, costMs={}",
                userId, (System.nanoTime() - startNs) / 1_000_000);
        return ApiResponse.fail("ORDER_CANCEL_FAILED", "取消订单失败（订单服务不可用或接口不匹配）");
    }

    public ApiResponse<Object> receiveOrder(Long userId, String orderCode) {
        long startNs = System.nanoTime();
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        String code = orderCode == null ? "" : orderCode.trim();
        if (code.isEmpty()) {
            return ApiResponse.fail("INVALID_ORDER_CODE", "订单号不能为空");
        }
        try {
            Object raw = mallOrderClient.receive(Map.of("tradeCode", code));
            ApiResponse<Object> resp = toApiResponse(raw, "ORDER_RECEIVE_FAILED", "确认收货失败", true);
            if (resp != null && resp.isSuccess()) {
                log.info("order.api.receive success, userId={}, costMs={}",
                        userId, (System.nanoTime() - startNs) / 1_000_000);
                return resp;
            }
            if (resp != null && resp.getMessage() != null && !resp.getMessage().trim().isEmpty()) {
                return ApiResponse.fail("ORDER_RECEIVE_FAILED", resp.getMessage().trim());
            }
        } catch (Exception e) {
            log.debug("order.api.receive failed, userId={}, err={}", userId, e.toString());
        }

        log.warn("order.api.receive failed, userId={}, costMs={}",
                userId, (System.nanoTime() - startNs) / 1_000_000);
        return ApiResponse.fail("ORDER_RECEIVE_FAILED", "确认收货失败（订单服务不可用或接口不匹配）");
    }

    public ApiResponse<Object> applyAfterSale(Long userId, String orderCode, String reason) {
        long startNs = System.nanoTime();
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        String code = orderCode == null ? "" : orderCode.trim();
        if (code.isEmpty()) {
            return ApiResponse.fail("INVALID_ORDER_CODE", "订单号不能为空");
        }
        String r = reason == null ? "" : reason.trim();
        String normalizedReason = r.isEmpty() ? "用户发起退货/售后申请" : r;
        Map<String, Object> data = Map.of("tradeCode", code, "reason", normalizedReason);
        log.info("order.api.after_sale.apply accepted, userId={}, costMs={}",
                userId, (System.nanoTime() - startNs) / 1_000_000);
        return ApiResponse.ok(data);
    }

    public ApiResponse<Object> markOrderPaid(Long userId, String orderCode, String payChannel) {
        long startNs = System.nanoTime();
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        String code = orderCode == null ? "" : orderCode.trim();
        if (code.isEmpty()) {
            return ApiResponse.fail("INVALID_ORDER_CODE", "订单号不能为空");
        }
        String channel = payChannel == null ? "" : payChannel.trim();
        if (channel.isEmpty()) {
            channel = "alipay";
        }
        Map<String, Object> data = Map.of(
                "tradeCode", code,
                "payChannel", channel,
                "statusName", "已支付"
        );
        log.info("order.pay.mock.success accepted, userId={}, costMs={}",
                userId, (System.nanoTime() - startNs) / 1_000_000);
        return ApiResponse.ok(data);
    }

    public ApiResponse<String> submitOrderByPayload(Object payload) {
        long startNs = System.nanoTime();
        try {
            Object normalized = normalizeSubmitPayload(payload);
            Object raw = mallOrderClient.submit(normalized);
            ApiResponse<String> resp = toSubmitOrderResponse(raw, "ORDER_SUBMIT_FAILED", "提交订单失败，请稍后重试");
            boolean ok = resp != null && resp.isSuccess();
            log.info("order.api.submit.payload result, ok={}, code={}, costMs={}",
                    ok, resp != null ? resp.getCode() : null, (System.nanoTime() - startNs) / 1_000_000);
            return resp != null ? resp : ApiResponse.fail("ORDER_SUBMIT_FAILED", "提交订单失败，请稍后重试");
        } catch (Exception e) {
            log.warn("order.api.submit.payload failed, err={}", e.toString());
            return ApiResponse.fail("ORDER_SUBMIT_FAILED", "提交订单失败，请稍后重试");
        }
    }

    public ApiResponse<Object> confirmOrderByPayload(Object payload) {
        long startNs = System.nanoTime();
        try {
            Object raw = mallOrderClient.confirm(payload);
            ApiResponse<Object> resp = toApiResponse(raw, "ORDER_CONFIRM_FAILED", "订单确认失败", false);
            boolean ok = resp != null && resp.isSuccess();
            log.info("order.api.confirm.payload result, ok={}, code={}, costMs={}",
                    ok, resp != null ? resp.getCode() : null, (System.nanoTime() - startNs) / 1_000_000);
            return resp != null ? resp : ApiResponse.fail("ORDER_CONFIRM_FAILED", "订单确认失败");
        } catch (Exception e) {
            log.warn("order.api.confirm.payload failed, err={}", e.toString());
            return ApiResponse.fail("ORDER_CONFIRM_FAILED", "订单确认失败");
        }
    }

    private Object extractSubmitBodyFromConfirmData(Object data, Long userId, List<String> cartItemIds) {
        if (data == null) {
            return buildFallbackSubmitOrderRequest(cartItemIds);
        }
        Map<String, Object> root = toStringObjectMap(data);
        if (root == null) {
            return buildFallbackSubmitOrderRequest(cartItemIds);
        }
        Object candidate = firstNonNull(
                root.get("orderSubmitDTO"),
                root.get("orderSubmitDto"),
                root.get("submitDTO"),
                root.get("submitDto"),
                root.get("orderSubmit"),
                root.get("submit")
        );
        Map<String, Object> candidateMap = candidate != null ? toStringObjectMap(candidate) : null;
        if (candidateMap != null) {
            return normalizeSubmitDtoCandidate(candidateMap, root, cartItemIds);
        }
        return buildOrderSubmitDtoFromConfirmData(root, cartItemIds);
    }

    private Map<String, Object> buildConfirmOrderRequest(List<String> cartItemIds) {
        List<String> ids = normalizeIdList(cartItemIds);
        List<Map<String, Object>> items = new ArrayList<>();
        for (String id : ids) {
            Long cartId = parseLong(id);
            if (cartId == null) {
                continue;
            }
            items.add(Map.of("shoppingCartId", cartId));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", items);
        body.put("couponIds", List.of());
        return body;
    }

    private Map<String, Object> buildFallbackSubmitOrderRequest(List<String> cartItemIds) {
        return buildConfirmOrderRequest(cartItemIds);
    }

    private Object normalizeSubmitPayload(Object payload) {
        if (payload == null) {
            return null;
        }
        Map<String, Object> map = toStringObjectMap(payload);
        if (map == null) {
            return payload;
        }
        boolean hasDeliveryAddressId = map.containsKey("deliveryAddressId");
        boolean hasTradeCode = map.containsKey("tradeCode");
        boolean hasItems = map.get("items") instanceof List<?>;
        if (hasDeliveryAddressId && hasTradeCode && hasItems) {
            return payload;
        }

        if (looksLikeOrderConfirmData(map)) {
            List<String> ids = extractCartItemIdsFromPayload(map);
            return buildOrderSubmitDtoFromConfirmData(map, ids);
        }

        if (map.containsKey("couponIds") && hasItems) {
            return normalizeSubmitDtoCandidate(map, map, extractCartItemIdsFromPayload(map));
        }

        return payload;
    }

    private boolean looksLikeOrderConfirmData(Map<String, Object> map) {
        if (map == null || map.isEmpty()) {
            return false;
        }
        if (map.containsKey("defaultAddress") || map.containsKey("addressList")) {
            return true;
        }
        return map.containsKey("totalAmount")
                || map.containsKey("payAmount")
                || map.containsKey("couponAmount")
                || map.containsKey("coupons");
    }

    private List<String> extractCartItemIdsFromPayload(Map<String, Object> map) {
        if (map == null) {
            return List.of();
        }
        Object itemsRaw = map.get("items");
        if (!(itemsRaw instanceof List<?> items)) {
            return List.of();
        }
        List<String> ids = new ArrayList<>();
        for (Object it : items) {
            Map<String, Object> itMap = toStringObjectMap(it);
            if (itMap == null) {
                continue;
            }
            String id = firstNonBlankString(itMap, List.of("shoppingCartId", "id", "cartItemId", "cartId"));
            if (id != null) {
                ids.add(id);
            }
        }
        return normalizeIdList(ids);
    }

    private Map<String, Object> normalizeSubmitDtoCandidate(Map<String, Object> candidate,
                                                            Map<String, Object> root,
                                                            List<String> cartItemIds) {
        Map<String, Object> submit = new LinkedHashMap<>();
        String tradeCode = firstNonBlankString(candidate, List.of("tradeCode"));
        if (tradeCode == null) {
            tradeCode = firstNonBlankString(root, List.of("tradeCode"));
        }
        if (tradeCode != null) {
            submit.put("tradeCode", tradeCode);
        }
        Long addressId = firstNonNullLong(candidate, List.of("deliveryAddressId"));
        if (addressId == null) {
            addressId = resolveDeliveryAddressId(root);
        }
        if (addressId != null) {
            submit.put("deliveryAddressId", addressId);
        }
        String remark = firstNonBlankString(candidate, List.of("remark"));
        if (remark == null) {
            remark = firstNonBlankString(root, List.of("remark"));
        }
        submit.put("remark", remark != null ? remark : "");
        List<Map<String, Object>> items = buildSettlementItemsFromCandidate(candidate.get("items"), cartItemIds, root);
        submit.put("items", items);
        return submit;
    }

    private Map<String, Object> buildOrderSubmitDtoFromConfirmData(Map<String, Object> confirmData, List<String> cartItemIds) {
        Map<String, Object> submit = new LinkedHashMap<>();
        String tradeCode = firstNonBlankString(confirmData, List.of("tradeCode", "token", "confirmToken", "tradeToken"));
        if (tradeCode != null) {
            submit.put("tradeCode", tradeCode);
        }
        Long addressId = resolveDeliveryAddressId(confirmData);
        if (addressId != null) {
            submit.put("deliveryAddressId", addressId);
        }
        String remark = firstNonBlankString(confirmData, List.of("remark"));
        submit.put("remark", remark != null ? remark : "");
        submit.put("items", buildSettlementItemsFromCartIds(cartItemIds, confirmData));
        return submit;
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

    private List<Map<String, Object>> buildSettlementItemsFromCartIds(List<String> cartItemIds, Map<String, Object> confirmData) {
        List<String> ids = normalizeIdList(cartItemIds);
        List<Map<String, Object>> items = new ArrayList<>();
        for (String id : ids) {
            Long cartId = parseLong(id);
            if (cartId == null) {
                continue;
            }
            LinkedHashMap<String, Object> it = new LinkedHashMap<>();
            it.put("shoppingCartId", cartId);
            Long couponId = resolveCouponIdForCart(confirmData, cartId);
            it.put("couponId", couponId);
            items.add(it);
        }
        return items;
    }

    private List<Map<String, Object>> buildSettlementItemsFromCandidate(Object itemsRaw, List<String> cartItemIds, Map<String, Object> root) {
        if (itemsRaw instanceof List<?> list && !list.isEmpty()) {
            List<Map<String, Object>> items = new ArrayList<>();
            for (Object o : list) {
                Map<String, Object> m = toStringObjectMap(o);
                if (m == null) {
                    continue;
                }
                Long cartId = firstNonNullLong(m, List.of("shoppingCartId", "id", "cartItemId", "cartId"));
                if (cartId == null) {
                    continue;
                }
                LinkedHashMap<String, Object> it = new LinkedHashMap<>();
                it.put("shoppingCartId", cartId);
                Long couponId = firstNonNullLong(m, List.of("couponId"));
                if (couponId == null) {
                    couponId = resolveCouponIdForCart(root, cartId);
                }
                it.put("couponId", couponId);
                items.add(it);
            }
            if (!items.isEmpty()) {
                return items;
            }
        }
        return buildSettlementItemsFromCartIds(cartItemIds, root);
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
        if (o instanceof Map<?, ?>) {
            try {
                return objectMapper.convertValue(o, Map.class);
            } catch (Exception e) {
                return null;
            }
        }
        try {
            return objectMapper.convertValue(o, Map.class);
        } catch (Exception e) {
            return null;
        }
    }

    private Object firstNonNull(Object... values) {
        if (values == null) {
            return null;
        }
        for (Object v : values) {
            if (v != null) {
                return v;
            }
        }
        return null;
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
        ApiResponse<Object> base = toApiResponse(raw, defaultCode, defaultMessage, false);
        if (base == null || !base.isSuccess()) {
            if (base != null && isServerErrorCode(base.getCode())) {
                return ApiResponse.fail(defaultCode, defaultMessage);
            }
            return base != null ? ApiResponse.fail(base.getCode(), base.getMessage()) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        Object data = base.getData();
        if (data == null) {
            return ApiResponse.ok(null);
        }
        if (data instanceof Map<?, ?> map) {
            String id = extractFirstString(map, List.of("orderNo", "orderSn", "sn", "orderId", "id"));
            return ApiResponse.ok(id);
        }
        if (data instanceof String s) {
            return ApiResponse.ok(s);
        }
        try {
            Map<?, ?> map = objectMapper.convertValue(data, Map.class);
            String id = extractFirstString(map, List.of("orderNo", "orderSn", "sn", "orderId", "id"));
            return ApiResponse.ok(id);
        } catch (Exception e) {
            return ApiResponse.ok(String.valueOf(data));
        }
    }

    private ApiResponse<Object> toApiResponse(Object raw, String defaultCode, String defaultMessage, boolean treatEmptyAsSuccess) {
        if (raw == null) {
            return treatEmptyAsSuccess ? ApiResponse.ok(null) : ApiResponse.fail(defaultCode, defaultMessage + "（空响应）");
        }
        if (raw instanceof Map<?, ?> map) {
            Boolean success = coerceBoolean(map.get("success"));
            String codeRaw = extractString(map, "code");
            Integer codeNum = parseHttpLikeCode(codeRaw, map.get("code"));
            if (codeNum != null && codeNum >= 400) {
                String message = extractString(map, "message");
                String c = codeRaw != null ? codeRaw : String.valueOf(codeNum);
                return ApiResponse.fail(c, message != null ? message : defaultMessage);
            }
            if (Boolean.FALSE.equals(success)) {
                String code = extractString(map, "code");
                String message = extractString(map, "message");
                return ApiResponse.fail(code != null ? code : defaultCode, message != null ? message : defaultMessage);
            }
            Object data = unwrap(map);
            return ApiResponse.ok(data);
        }
        if (raw instanceof Boolean b) {
            if (Boolean.TRUE.equals(b)) {
                return ApiResponse.ok(true);
            }
            return ApiResponse.fail(defaultCode, defaultMessage);
        }
        if (raw instanceof Number n) {
            return n.intValue() >= 0 ? ApiResponse.ok(n) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        try {
            Map<?, ?> map = objectMapper.convertValue(raw, Map.class);
            return toApiResponse(map, defaultCode, defaultMessage, treatEmptyAsSuccess);
        } catch (Exception e) {
            return ApiResponse.ok(raw);
        }
    }

    private boolean isServerErrorCode(String code) {
        Integer n = parseHttpLikeCode(code, code);
        return n != null && n >= 500;
    }

    private Integer parseHttpLikeCode(Object codeRaw, Object fallbackRaw) {
        if (codeRaw instanceof Number n) {
            return n.intValue();
        }
        String s = codeRaw != null ? String.valueOf(codeRaw).trim() : null;
        if (s == null || s.isEmpty()) {
            s = fallbackRaw != null ? String.valueOf(fallbackRaw).trim() : null;
        }
        if (s == null || s.isEmpty()) {
            return null;
        }
        if ("OK".equalsIgnoreCase(s) || "SUCCESS".equalsIgnoreCase(s)) {
            return 200;
        }
        int sign = 1;
        String v = s;
        if (v.startsWith("+")) {
            v = v.substring(1);
        } else if (v.startsWith("-")) {
            sign = -1;
            v = v.substring(1);
        }
        if (v.isEmpty() || !v.chars().allMatch(Character::isDigit)) {
            return null;
        }
        try {
            return Integer.parseInt(v) * sign;
        } catch (Exception e) {
            return null;
        }
    }

    private Object unwrap(Map<?, ?> map) {
        if (map == null) {
            return null;
        }
        if (map.containsKey("data")) {
            return map.get("data");
        }
        if (map.containsKey("result")) {
            return map.get("result");
        }
        return map;
    }

    private String extractFirstString(Map<?, ?> map, List<String> keys) {
        if (map == null || keys == null) {
            return null;
        }
        for (String k : keys) {
            String v = extractString(map, k);
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    private String extractString(Map<?, ?> map, String key) {
        if (map == null || key == null) {
            return null;
        }
        Object v = map.get(key);
        if (v == null) {
            return null;
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private Boolean coerceBoolean(Object data) {
        if (data instanceof Boolean b) {
            return b;
        }
        if (data instanceof Number n) {
            return n.intValue() != 0;
        }
        if (data instanceof String s) {
            String v = s.trim().toLowerCase();
            if (v.isEmpty()) {
                return null;
            }
            if ("true".equals(v) || "1".equals(v) || "yes".equals(v) || "y".equals(v)) {
                return true;
            }
            if ("false".equals(v) || "0".equals(v) || "no".equals(v) || "n".equals(v)) {
                return false;
            }
            return null;
        }
        try {
            return objectMapper.convertValue(data, Boolean.class);
        } catch (Exception e) {
            return null;
        }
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
