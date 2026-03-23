package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.OrderOperateDTO;
import cn.net.susan.sra.service.OrderService;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/order")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/submit")
    public ApiResponse<String> submit(@RequestBody Object body) {
        SubmitArgs args = tryParseSubmitArgs(body);
        if (args != null && args.userId != null && args.cartItemIds != null && !args.cartItemIds.isEmpty()) {
            return orderService.submitOrder(args.userId, args.cartItemIds);
        }
        return orderService.submitOrderByPayload(body);
    }

    @PostMapping("/confirm")
    public ApiResponse<Object> confirm(@RequestBody Object body) {
        if (isConfirmReqDtoStyle(body)) {
            return orderService.confirmOrderByPayload(body);
        }
        ConfirmArgs args = tryParseConfirmArgs(body);
        if (args != null && args.userId != null && args.cartItemIds != null && !args.cartItemIds.isEmpty()) {
            return orderService.confirmOrder(args.userId, args.cartItemIds);
        }
        return orderService.confirmOrderByPayload(body);
    }

    @PostMapping("/cancel")
    public ApiResponse<Object> cancel(@Valid @RequestBody OrderOperateDTO req) {
        Long userId = req != null ? req.getUserId() : null;
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        String tradeCode = req != null ? req.getTradeCode() : null;
        if (tradeCode == null || tradeCode.isBlank()) {
            return ApiResponse.fail("INVALID_TRADE_CODE", "订单编码不能为空");
        }
        return orderService.cancelOrder(userId, tradeCode);
    }

    @PostMapping("/receive")
    public ApiResponse<Object> receive(@Valid @RequestBody OrderOperateDTO req) {
        Long userId = req != null ? req.getUserId() : null;
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        String tradeCode = req != null ? req.getTradeCode() : null;
        if (tradeCode == null || tradeCode.isBlank()) {
            return ApiResponse.fail("INVALID_TRADE_CODE", "订单编码不能为空");
        }
        return orderService.receiveOrder(userId, tradeCode);
    }

    @PostMapping("/afterSale/apply")
    public ApiResponse<Object> applyAfterSale(@Valid @RequestBody OrderOperateDTO req) {
        Long userId = req != null ? req.getUserId() : null;
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        String tradeCode = req != null ? req.getTradeCode() : null;
        if (tradeCode == null || tradeCode.isBlank()) {
            return ApiResponse.fail("INVALID_TRADE_CODE", "订单编码不能为空");
        }
        String reason = req != null ? req.getReason() : null;
        return orderService.applyAfterSale(userId, tradeCode, reason);
    }

    @PostMapping("/pay/mockSuccess")
    public ApiResponse<Object> mockPaySuccess(@Valid @RequestBody OrderOperateDTO req) {
        Long userId = req != null ? req.getUserId() : null;
        if (userId == null) {
            return ApiResponse.fail("INVALID_USER_ID", "用户ID不合法");
        }
        String tradeCode = req != null ? req.getTradeCode() : null;
        if (tradeCode == null || tradeCode.isBlank()) {
            return ApiResponse.fail("INVALID_TRADE_CODE", "订单编码不能为空");
        }
        String payChannel = req != null ? req.getPayChannel() : null;
        return orderService.markOrderPaid(userId, tradeCode, payChannel);
    }

    private Long parseLongOrNull(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number n) {
            return n.longValue();
        }
        String s = String.valueOf(raw).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private SubmitArgs tryParseSubmitArgs(Object body) {
        if (!(body instanceof Map<?, ?> map)) {
            return null;
        }
        Long userId = parseLongOrNull(map.get("userId"));
        List<String> cartItemIds = firstNonEmptyIdList(
                map.get("cartItemIds"),
                map.get("shoppingCartIds"),
                map.get("cartIds"),
                map.get("ids")
        );
        if (userId == null || cartItemIds == null || cartItemIds.isEmpty()) {
            return null;
        }
        return new SubmitArgs(userId, cartItemIds);
    }

    private ConfirmArgs tryParseConfirmArgs(Object body) {
        if (!(body instanceof Map<?, ?> map)) {
            return null;
        }
        Long userId = parseLongOrNull(map.get("userId"));
        List<String> cartItemIds = firstNonEmptyIdList(
                map.get("shoppingCartIds"),
                map.get("cartItemIds"),
                map.get("cartIds"),
                map.get("ids")
        );
        if (userId == null || cartItemIds == null || cartItemIds.isEmpty()) {
            return null;
        }
        return new ConfirmArgs(userId, cartItemIds);
    }

    private boolean isConfirmReqDtoStyle(Object body) {
        if (!(body instanceof Map<?, ?> map)) {
            return false;
        }
        Object items = map.get("items");
        if (!(items instanceof List<?> list) || list.isEmpty()) {
            return false;
        }
        Object first = list.get(0);
        if (!(first instanceof Map<?, ?> firstMap)) {
            return false;
        }
        return firstMap.containsKey("shoppingCartId");
    }

    private String extractFirstNonBlankString(Map<?, ?> map, String... keys) {
        if (map == null || keys == null) {
            return null;
        }
        for (String k : keys) {
            if (k == null) {
                continue;
            }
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

    private List<String> firstNonEmptyIdList(Object... candidates) {
        if (candidates == null) {
            return List.of();
        }
        for (Object c : candidates) {
            List<String> ids = coerceStringList(c);
            if (!ids.isEmpty()) {
                return ids;
            }
        }
        return List.of();
    }

    private List<String> coerceStringList(Object raw) {
        if (raw == null) {
            return List.of();
        }
        if (raw instanceof List<?> list) {
            List<String> out = new ArrayList<>();
            for (Object x : list) {
                if (x == null) {
                    continue;
                }
                String s = String.valueOf(x).trim();
                if (!s.isEmpty()) {
                    out.add(s);
                }
            }
            return out;
        }
        String s = String.valueOf(raw).trim();
        return s.isEmpty() ? List.of() : List.of(s);
    }

    private record SubmitArgs(Long userId, List<String> cartItemIds) {
    }

    private record ConfirmArgs(Long userId, List<String> cartItemIds) {
    }
}
