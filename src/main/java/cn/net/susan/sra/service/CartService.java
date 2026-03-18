package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallShoppingCartClient;
import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartConditionDTO;
import cn.net.susan.sra.client.dto.ShoppingCartDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.BusinessException;
import cn.net.susan.sra.domain.CartAddRequest;
import cn.net.susan.sra.domain.CartAddResponse;
import cn.net.susan.sra.domain.CartDeleteItemRequest;
import cn.net.susan.sra.domain.CartUpdateQuantityRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class CartService {

    private final MallShoppingCartClient mallShoppingCartClient;
    private final ObjectMapper objectMapper;

    private static final Pattern PRODUCT_ID_PATTERN = Pattern.compile("(\\d+)");

    /**
     * 加入购物车（布尔语义）
     *
     * @param userId    用户ID
     * @param productId 商品ID
     * @param quantity  购买数量
     * @return true 表示加入成功
     */
    public boolean addToCart(Long userId, Long productId, Integer quantity) {
        ApiResponse<Boolean> resp = addToCartDetailed(userId, productId, quantity);
        return resp != null && resp.isSuccess();
    }

    /**
     * 加入购物车（面向接口层的门面）
     *
     * @param request 包含用户ID、商品ID（字符串，支持提取数字）与数量
     * @return 操作结果与购物车数量汇总
     */
    public CartAddResponse addToCart(CartAddRequest request) {
        long startNs = System.nanoTime();
        String userIdRaw = request != null ? request.getUserId() : null;
        String productIdRaw = request != null ? request.getProductId() : null;
        Integer quantity = request != null && request.getQuantity() != null ? request.getQuantity() : 1;
        Long userId = parseRequiredId(userIdRaw, "INVALID_USER_ID", "用户ID不合法");
        Long productId = parseProductId(productIdRaw);
        if (productId == null) {
            log.warn("cart.api.add invalid productId, userId={}, productIdRaw={}", userId, productIdRaw);
            throw new BusinessException(HttpStatus.OK, "INVALID_PRODUCT_ID", "无法解析商品ID");
        }
        int q = Math.max(quantity, 1);
        log.info("cart.api.add start, userId={}, productId={}, quantity={}", userId, productId, q);
        ApiResponse<Boolean> addResp = addToCartDetailed(userId, productId, q);
        if (addResp == null || !addResp.isSuccess()) {
            String code = addResp != null ? addResp.getCode() : "CART_ADD_FAILED";
            String msg = addResp != null ? addResp.getMessage() : "加入购物车失败";
            log.warn("cart.api.add failed, userId={}, productId={}, code={}, costMs={}",
                    userId, productId, code, (System.nanoTime() - startNs) / 1_000_000);
            throw new BusinessException(HttpStatus.OK, code, msg);
        }

        ShoppingCartBuyDTO cart = queryCart(userId);
        int cartQuantityTotal = countTotalQuantity(cart);
        CartAddResponse resp = new CartAddResponse();
        resp.setAdded(true);
        resp.setCartQuantityTotal(cartQuantityTotal);
        log.info("cart.api.add success, userId={}, productId={}, cartQuantityTotal={}, costMs={}",
                userId, productId, cartQuantityTotal, (System.nanoTime() - startNs) / 1_000_000);
        return resp;
    }

    /**
     * 更新购物车条目数量（面向接口层的门面）
     *
     * @param request 包含用户ID、条目ID与目标数量
     * @return 操作结果与购物车数量汇总
     */
    public CartAddResponse updateQuantity(CartUpdateQuantityRequest request) {
        long startNs = System.nanoTime();
        String userIdRaw = request != null ? request.getUserId() : null;
        String cartItemIdRaw = request != null ? request.getCartItemId() : null;
        Long userId = parseRequiredId(userIdRaw, "INVALID_USER_ID", "用户ID不合法");
        Long cartItemId = parseRequiredId(cartItemIdRaw, "INVALID_CART_ITEM_ID", "购物车条目ID不合法");
        Integer quantity = request != null ? request.getQuantity() : null;
        log.info("cart.api.updateQuantity start, userId={}, cartItemId={}, quantity={}", userId, cartItemId, quantity);
        ApiResponse<Boolean> updateResp = updateCartItemQuantityStrictDetailed(userId, cartItemId, quantity);
        if (updateResp == null || !updateResp.isSuccess()) {
            String code = updateResp != null ? updateResp.getCode() : "CART_UPDATE_FAILED";
            String msg = updateResp != null ? updateResp.getMessage() : "修改购物车数量失败";
            log.warn("cart.api.updateQuantity failed, userId={}, cartItemId={}, code={}, costMs={}",
                    userId, cartItemId, code, (System.nanoTime() - startNs) / 1_000_000);
            throw new BusinessException(HttpStatus.OK, code, msg);
        }
        ShoppingCartBuyDTO cart = queryCart(userId);
        int cartQuantityTotal = countTotalQuantity(cart);
        CartAddResponse resp = new CartAddResponse();
        resp.setAdded(true);
        resp.setCartQuantityTotal(cartQuantityTotal);
        log.info("cart.api.updateQuantity success, userId={}, cartItemId={}, cartQuantityTotal={}, costMs={}",
                userId, cartItemId, cartQuantityTotal, (System.nanoTime() - startNs) / 1_000_000);
        return resp;
    }

    /**
     * 删除购物车条目（面向接口层的门面）
     *
     * @param request 包含用户ID与条目ID
     * @return 操作结果与购物车数量汇总
     */
    public CartAddResponse deleteItem(CartDeleteItemRequest request) {
        long startNs = System.nanoTime();
        String userIdRaw = request != null ? request.getUserId() : null;
        String cartItemIdRaw = request != null ? request.getCartItemId() : null;
        Long userId = parseRequiredId(userIdRaw, "INVALID_USER_ID", "用户ID不合法");
        Long cartItemId = parseRequiredId(cartItemIdRaw, "INVALID_CART_ITEM_ID", "购物车条目ID不合法");
        log.info("cart.api.deleteItem start, userId={}, cartItemId={}", userId, cartItemId);
        ApiResponse<Boolean> delResp = deleteCartItemDetailed(userId, cartItemId);
        if (delResp == null || !delResp.isSuccess()) {
            String code = delResp != null ? delResp.getCode() : "CART_DELETE_FAILED";
            String msg = delResp != null ? delResp.getMessage() : "删除购物车商品失败";
            log.warn("cart.api.deleteItem failed, userId={}, cartItemId={}, code={}, costMs={}",
                    userId, cartItemId, code, (System.nanoTime() - startNs) / 1_000_000);
            throw new BusinessException(HttpStatus.OK, code, msg);
        }
        ShoppingCartBuyDTO cart = queryCart(userId);
        int cartQuantityTotal = countTotalQuantity(cart);
        CartAddResponse resp = new CartAddResponse();
        resp.setAdded(true);
        resp.setCartQuantityTotal(cartQuantityTotal);
        log.info("cart.api.deleteItem success, userId={}, cartItemId={}, cartQuantityTotal={}, costMs={}",
                userId, cartItemId, cartQuantityTotal, (System.nanoTime() - startNs) / 1_000_000);
        return resp;
    }

    /**
     * 加入购物车（详细结果）
     *
     * @param userId    用户ID
     * @param productId 商品ID
     * @param quantity  数量
     * @return 统一响应，包含成功状态与错误码
     */
    public ApiResponse<Boolean> addToCartDetailed(Long userId, Long productId, Integer quantity) {
        long startNs = System.nanoTime();
        ShoppingCartDTO dto = new ShoppingCartDTO();
        dto.setUserId(userId);
        dto.setProductId(productId);
        dto.setQuantity(quantity);
        Object raw = mallShoppingCartClient.addShoppingCart(dto);
        ApiResponse<Boolean> resp;
        if (raw == null) {
            resp = ApiResponse.ok(true);
        } else if (raw instanceof Boolean) {
            resp = ApiResponse.ok(true);
        } else if (raw instanceof String s) {
            String v = s.trim().toLowerCase();
            if ("true".equals(v) || "false".equals(v)) {
                resp = ApiResponse.ok(true);
            } else {
                resp = toApiResponse(raw, "CART_ADD_FAILED", "加入购物车失败", false);
            }
        } else {
            resp = toApiResponse(raw, "CART_ADD_FAILED", "加入购物车失败", false);
        }
        boolean ok = resp != null && resp.isSuccess();
        log.info("cart.service.add result, userId={}, productId={}, quantity={}, ok={}, code={}, costMs={}",
                userId, productId, quantity, ok, resp != null ? resp.getCode() : null, (System.nanoTime() - startNs) / 1_000_000);
        return resp == null ? ApiResponse.fail("CART_ADD_FAILED", "加入购物车失败（空响应）") : resp;
    }

    /**
     * 更新购物车条目数量（详细结果）
     *
     * @param userId     用户ID
     * @param cartItemId 购物车条目ID
     * @param quantity   目标数量
     * @return 统一响应
     */
    public ApiResponse<Boolean> updateCartItemQuantityDetailed(Long userId, Long cartItemId, Integer quantity) {
        long startNs = System.nanoTime();
        ShoppingCartDTO dto = new ShoppingCartDTO();
        dto.setId(cartItemId);
        dto.setUserId(userId);
        dto.setQuantity(quantity);
        Long productId = resolveProductId(userId, cartItemId);
        if (productId != null) {
            dto.setProductId(productId);
        }
        Object raw = tryUpdateShoppingCart(dto);
        ApiResponse<Boolean> resp = toApiResponse(raw, "CART_UPDATE_FAILED", "修改购物车数量失败", true);
        boolean ok = resp != null && resp.isSuccess();
        log.info("cart.service.update result, userId={}, cartItemId={}, quantity={}, ok={}, code={}, costMs={}",
                userId, cartItemId, quantity, ok, resp != null ? resp.getCode() : null, (System.nanoTime() - startNs) / 1_000_000);
        return resp == null ? ApiResponse.fail("CART_UPDATE_FAILED", "修改购物车数量失败（空响应）") : resp;
    }

    public ApiResponse<Boolean> updateCartItemQuantityStrictDetailed(Long userId, Long cartItemId, Integer quantity) {
        long startNs = System.nanoTime();
        ShoppingCartDTO dto = new ShoppingCartDTO();
        dto.setId(cartItemId);
        dto.setUserId(userId);
        dto.setQuantity(quantity);
        Long productId = resolveProductId(userId, cartItemId);
        if (productId != null) {
            dto.setProductId(productId);
        }
        Object raw;
        try {
            raw = mallShoppingCartClient.updateShoppingCart(dto);
        } catch (Exception e1) {
            try {
                raw = mallShoppingCartClient.updateShoppingCartNum(dto);
            } catch (Exception e2) {
                log.warn("cart.service.update.strict failed, userId={}, cartItemId={}, costMs={}",
                        userId, cartItemId, (System.nanoTime() - startNs) / 1_000_000);
                return ApiResponse.fail("CART_UPDATE_FAILED", "修改购物车数量失败");
            }
        }
        ApiResponse<Boolean> resp = toApiResponse(raw, "CART_UPDATE_FAILED", "修改购物车数量失败", true);
        boolean ok = resp != null && resp.isSuccess();
        log.info("cart.service.update.strict result, userId={}, cartItemId={}, quantity={}, ok={}, code={}, costMs={}",
                userId, cartItemId, quantity, ok, resp != null ? resp.getCode() : null, (System.nanoTime() - startNs) / 1_000_000);
        return resp == null ? ApiResponse.fail("CART_UPDATE_FAILED", "修改购物车数量失败（空响应）") : resp;
    }

    /**
     * 删除购物车条目（详细结果）
     *
     * @param userId     用户ID
     * @param cartItemId 条目ID
     * @return 统一响应
     */
    public ApiResponse<Boolean> deleteCartItemDetailed(Long userId, Long cartItemId) {
        long startNs = System.nanoTime();
        Object raw = tryDeleteShoppingCart(List.of(cartItemId));
        ApiResponse<Boolean> resp = toDeleteApiResponse(raw, "CART_DELETE_FAILED", "删除购物车商品失败");
        boolean ok = resp != null && resp.isSuccess();
        log.info("cart.service.delete result, userId={}, cartItemId={}, ok={}, code={}, costMs={}",
                userId, cartItemId, ok, resp != null ? resp.getCode() : null, (System.nanoTime() - startNs) / 1_000_000);
        if (resp != null && resp.isSuccess()) {
            return resp;
        }
        ShoppingCartDTO fallback = new ShoppingCartDTO();
        fallback.setId(cartItemId);
        fallback.setUserId(userId);
        fallback.setQuantity(0);
        Object raw2 = tryUpdateShoppingCart(fallback);
        ApiResponse<Boolean> resp2 = toApiResponse(raw2, "CART_DELETE_FAILED", "删除购物车商品失败", true);
        boolean ok2 = resp2 != null && resp2.isSuccess();
        log.info("cart.service.delete.fallback result, userId={}, cartItemId={}, ok={}, code={}, costMs={}",
                userId, cartItemId, ok2, resp2 != null ? resp2.getCode() : null, (System.nanoTime() - startNs) / 1_000_000);
        return resp2 == null ? ApiResponse.fail("CART_DELETE_FAILED", "删除购物车商品失败（空响应）") : resp2;
    }

    /**
     * 批量删除购物车条目（面向接口层）
     * 上游接口要求传入购物车条目ID集合，不支持实体入参
     *
     * @param idRaws 购物车条目ID集合（字符串形式，避免前端精度丢失）
     * @return 影响行数（兼容上游返回）
     */
    public int deleteShoppingCart(List<String> idRaws) {
        List<Long> ids = normalizeIdList(idRaws);
        Object raw = tryDeleteShoppingCart(ids);
        return unwrapDeleteRows(raw);
    }

    /**
     * 查询购物车详情
     *
     * @param userId 用户ID
     * @return 购物车实体
     */
    public ShoppingCartBuyDTO queryCart(Long userId) {
        long startNs = System.nanoTime();
        ShoppingCartConditionDTO conditionDTO = new ShoppingCartConditionDTO();
        conditionDTO.setUserId(userId);
        Object raw = mallShoppingCartClient.getShoppingCartProduct(conditionDTO);
        ShoppingCartBuyDTO cart = unwrap(raw, ShoppingCartBuyDTO.class);
        log.info("cart.service.query result, userId={}, totalQuantity={}, costMs={}",
                userId, countTotalQuantity(cart), (System.nanoTime() - startNs) / 1_000_000);
        return cart;
    }

    /**
     * 查询购物车详情（字符串用户ID入口）
     *
     * @param userIdRaw 字符串用户ID
     * @return 购物车实体
     */
    public ShoppingCartBuyDTO queryCart(String userIdRaw) {
        Long userId = parseRequiredId(userIdRaw, "INVALID_USER_ID", "用户ID不合法");
        return queryCart(userId);
    }

    /**
     * 统计购物车商品总数量
     *
     * @param cart 购物车实体
     * @return 商品总数量
     */
    public int countTotalQuantity(ShoppingCartBuyDTO cart) {
        if (cart == null) {
            return 0;
        }
        List<CouponGroupProductDTO> groups = cart.getCouponGroupProductWebEntityList();
        if (groups == null || groups.isEmpty()) {
            return 0;
        }
        int sum = 0;
        for (CouponGroupProductDTO group : groups) {
            if (group == null || group.getShoppingCartList() == null) {
                continue;
            }
            for (ShoppingCartProductDTO item : group.getShoppingCartList()) {
                if (item == null || item.getQuantity() == null) {
                    continue;
                }
                sum += Math.max(item.getQuantity(), 0);
            }
        }
        return sum;
    }

    private Object tryUpdateShoppingCart(ShoppingCartDTO dto) {
        try {
            return mallShoppingCartClient.updateShoppingCart(dto);
        } catch (Exception e1) {
            try {
                return mallShoppingCartClient.updateShoppingCartNum(dto);
            } catch (Exception e2) {
                return mallShoppingCartClient.addShoppingCart(dto);
            }
        }
    }

    private Object tryDeleteShoppingCart(List<Long> ids) {
        try {
            return mallShoppingCartClient.deleteShoppingCart(ids);
        } catch (Exception e1) {
            try {
                return mallShoppingCartClient.delShoppingCart(ids);
            } catch (Exception e2) {
                return null;
            }
        }
    }

    private Long resolveProductId(Long userId, Long cartItemId) {
        if (userId == null || cartItemId == null) {
            return null;
        }
        try {
            ShoppingCartBuyDTO cart = queryCart(userId);
            List<CouponGroupProductDTO> groups = cart != null ? cart.getCouponGroupProductWebEntityList() : null;
            if (groups == null || groups.isEmpty()) {
                return null;
            }
            for (CouponGroupProductDTO group : groups) {
                if (group == null || group.getShoppingCartList() == null) {
                    continue;
                }
                for (ShoppingCartProductDTO item : group.getShoppingCartList()) {
                    if (item != null && cartItemId.equals(item.getId()) && item.getProductId() != null) {
                        return item.getProductId();
                    }
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private ApiResponse<Boolean> toDeleteApiResponse(Object raw, String defaultCode, String defaultMessage) {
        if (raw == null) {
            return ApiResponse.ok(true);
        }
        if (raw instanceof Map<?, ?> map) {
            Boolean success = coerceBoolean(map.get("success"));
            if (Boolean.FALSE.equals(success)) {
                String code = extractString(map, "code");
                String message = extractString(map, "message");
                return ApiResponse.fail(code != null ? code : defaultCode, message != null ? message : defaultMessage);
            }
            return ApiResponse.ok(true);
        }
        if (raw instanceof Boolean b) {
            return Boolean.TRUE.equals(b) ? ApiResponse.ok(true) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        if (raw instanceof Number n) {
            return n.intValue() >= 0 ? ApiResponse.ok(true) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        try {
            Integer rows = objectMapper.convertValue(raw, Integer.class);
            return rows != null && rows >= 0 ? ApiResponse.ok(true) : ApiResponse.fail(defaultCode, defaultMessage);
        } catch (Exception e) {
            return ApiResponse.ok(true);
        }
    }

    private int unwrapDeleteRows(Object raw) {
        if (raw == null) {
            return 0;
        }
        if (raw instanceof Number n) {
            return n.intValue();
        }
        if (raw instanceof Boolean b) {
            return Boolean.TRUE.equals(b) ? 1 : 0;
        }
        if (raw instanceof Map<?, ?> map) {
            Boolean success = coerceBoolean(map.get("success"));
            if (Boolean.FALSE.equals(success)) {
                String code = extractString(map, "code");
                String message = extractString(map, "message");
                throw new BusinessException(HttpStatus.OK, code != null ? code : "CART_DELETE_FAILED",
                        message != null ? message : "删除购物车商品失败");
            }
            Integer rows = unwrap(map, Integer.class);
            return rows != null ? rows : 0;
        }
        try {
            Integer rows = objectMapper.convertValue(raw, Integer.class);
            return rows != null ? rows : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private List<Long> normalizeIdList(List<String> idRaws) {
        if (idRaws == null || idRaws.isEmpty()) {
            throw new BusinessException(HttpStatus.OK, "INVALID_CART_ITEM_ID", "购物车条目ID不合法");
        }
        List<Long> ids = idRaws.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> parseRequiredId(s, "INVALID_CART_ITEM_ID", "购物车条目ID不合法"))
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            throw new BusinessException(HttpStatus.OK, "INVALID_CART_ITEM_ID", "购物车条目ID不合法");
        }
        return ids;
    }

    private ApiResponse<Boolean> toApiResponse(Object raw, String defaultCode, String defaultMessage, boolean treatEmptyAsSuccess) {
        if (raw == null) {
            return treatEmptyAsSuccess ? ApiResponse.ok(true) : ApiResponse.fail(defaultCode, defaultMessage + "（空响应）");
        }
        if (raw instanceof Map<?, ?> map) {
            Boolean ok = unwrap(map, Boolean.class);
            Boolean success = coerceBoolean(map.get("success"));
            if (Boolean.FALSE.equals(success) || !Boolean.TRUE.equals(ok)) {
                String code = extractString(map, "code");
                String message = extractString(map, "message");
                return ApiResponse.fail(code != null ? code : defaultCode, message != null ? message : defaultMessage);
            }
            return ApiResponse.ok(true);
        }
        Boolean ok = unwrap(raw, Boolean.class);
        if (Boolean.TRUE.equals(ok)) {
            return ApiResponse.ok(true);
        }
        return ApiResponse.fail(defaultCode, defaultMessage);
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

    private <T> T unwrap(Object raw, Class<T> type) {
        Object data = raw;
        if (data instanceof Map<?, ?> map) {
            if (map.containsKey("data")) {
                data = map.get("data");
            } else if (map.containsKey("result")) {
                data = map.get("result");
            } else {
                log.warn("cart.service.unwrap unexpected wrapper keys, targetType={}, keys={}",
                        type.getSimpleName(), map.keySet());
            }
        }
        if (data == null) {
            return null;
        }
        if (type == Boolean.class) {
            return type.cast(coerceBoolean(data));
        }
        if (type.isInstance(data)) {
            return type.cast(data);
        }
        return objectMapper.convertValue(data, type);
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
            if ("true".equals(v) || "1".equals(v) || "yes".equals(v)) {
                return true;
            }
            if ("false".equals(v) || "0".equals(v) || "no".equals(v)) {
                return false;
            }
            return null;
        }
        return objectMapper.convertValue(data, Boolean.class);
    }

    private Long parseProductId(String rawProductId) {
        if (rawProductId == null || rawProductId.isBlank()) {
            return null;
        }
        Matcher matcher = PRODUCT_ID_PATTERN.matcher(rawProductId);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Long parseRequiredId(String raw, String code, String message) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.OK, code, message);
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(HttpStatus.OK, code, message);
        }
    }
}
