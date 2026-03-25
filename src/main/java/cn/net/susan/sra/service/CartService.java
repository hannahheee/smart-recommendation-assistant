package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallShoppingCartClient;
import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartConditionDTO;
import cn.net.susan.sra.client.dto.ShoppingCartDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.CartAddRequest;
import cn.net.susan.sra.domain.CartAddResponse;
import cn.net.susan.sra.domain.CartDeleteItemRequest;
import cn.net.susan.sra.domain.CartUpdateQuantityRequest;
import cn.net.susan.sra.util.AssertUtil;
import cn.net.susan.sra.util.ClientResponseResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 购物车 服务层
 *
 * 封装对商城购物车服务的访问，提供面向 Controller 的入参解析、断言校验与统一响应结构。
 * 外部接口返回值存在历史兼容差异时，在本层进行统一归一化处理。
 *
 * @author 苏三 该项目是知识星球：java突击队 的内部项目
 * @date 2026-03-24
 */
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
        String userIdRaw = request != null ? request.getUserId() : null;
        String productIdRaw = request != null ? request.getProductId() : null;
        Integer quantity = request != null && request.getQuantity() != null ? request.getQuantity() : 1;
        Long userId = parseRequiredId(userIdRaw, "INVALID_USER_ID", "用户ID不合法");
        Long productId = parseProductId(productIdRaw);
        // 统一在断言处抛出业务异常，由全局异常处理器转换为标准响应
        AssertUtil.notNull(productId, HttpStatus.OK, "INVALID_PRODUCT_ID", "无法解析商品ID");

        int q = Math.max(quantity, 1);
        log.info("cart.api.add start, userId={}, productId={}, quantity={}", userId, productId, q);

        ApiResponse<Boolean> addResp = addToCartDetailed(userId, productId, q);

        // 提前提取 code/message，避免空响应导致的空指针，同时保证错误码向下透传
        boolean addOk = addResp != null && addResp.isSuccess();
        String addCode = addResp != null ? addResp.getCode() : "CART_ADD_FAILED";
        String addMsg = addResp != null ? addResp.getMessage() : "加入购物车失败";
        AssertUtil.isTrue(addOk, HttpStatus.OK, addCode, addMsg);

        ShoppingCartBuyDTO cart = queryCart(userId);
        int cartQuantityTotal = countTotalQuantity(cart);
        CartAddResponse resp = new CartAddResponse();
        resp.setAdded(true);
        resp.setCartQuantityTotal(cartQuantityTotal);
        log.info("cart.api.add success, userId={}, productId={}, cartQuantityTotal={}",
                userId, productId, cartQuantityTotal);
        return resp;
    }

    /**
     * 更新购物车条目数量（面向接口层的门面）
     *
     * @param request 包含用户ID、条目ID与目标数量
     * @return 操作结果与购物车数量汇总
     */
    public CartAddResponse updateQuantity(CartUpdateQuantityRequest request) {
        String userIdRaw = request != null ? request.getUserId() : null;
        String cartItemIdRaw = request != null ? request.getCartItemId() : null;
        Long userId = parseRequiredId(userIdRaw, "INVALID_USER_ID", "用户ID不合法");
        Long cartItemId = parseRequiredId(cartItemIdRaw, "INVALID_CART_ITEM_ID", "购物车条目ID不合法");
        Integer quantity = request != null ? request.getQuantity() : null;
        log.info("cart.api.updateQuantity start, userId={}, cartItemId={}, quantity={}", userId, cartItemId, quantity);

        ApiResponse<Boolean> updateResp = updateCartItemQuantityStrictDetailed(userId, cartItemId, quantity);
        // 统一断言失败即抛出 BusinessException，交由全局异常处理器返回 ApiResponse.fail(...)

        boolean updateOk = updateResp != null && updateResp.isSuccess();
        String updateCode = updateResp != null ? updateResp.getCode() : "CART_UPDATE_FAILED";
        String updateMsg = updateResp != null ? updateResp.getMessage() : "修改购物车数量失败";
        AssertUtil.isTrue(updateOk, HttpStatus.OK, updateCode, updateMsg);

        ShoppingCartBuyDTO cart = queryCart(userId);
        int cartQuantityTotal = countTotalQuantity(cart);
        CartAddResponse resp = new CartAddResponse();
        resp.setAdded(true);
        resp.setCartQuantityTotal(cartQuantityTotal);
        log.info("cart.api.updateQuantity success, userId={}, cartItemId={}, cartQuantityTotal={}",
                userId, cartItemId, cartQuantityTotal);
        return resp;
    }

    /**
     * 删除购物车条目（面向接口层的门面）
     *
     * @param request 包含用户ID与条目ID
     * @return 操作结果与购物车数量汇总
     */
    public CartAddResponse deleteItem(CartDeleteItemRequest request) {
        String userIdRaw = request != null ? request.getUserId() : null;
        String cartItemIdRaw = request != null ? request.getCartItemId() : null;
        Long userId = parseRequiredId(userIdRaw, "INVALID_USER_ID", "用户ID不合法");
        Long cartItemId = parseRequiredId(cartItemIdRaw, "INVALID_CART_ITEM_ID", "购物车条目ID不合法");
        log.info("cart.api.deleteItem start, userId={}, cartItemId={}", userId, cartItemId);

        ApiResponse<Boolean> delResp = deleteCartItemDetailed(userId, cartItemId);

        // 失败时以断言方式抛出，避免业务逻辑里出现大量 if + fail 分支
        boolean delOk = delResp != null && delResp.isSuccess();
        String delCode = delResp != null ? delResp.getCode() : "CART_DELETE_FAILED";
        String delMsg = delResp != null ? delResp.getMessage() : "删除购物车商品失败";
        AssertUtil.isTrue(delOk, HttpStatus.OK, delCode, delMsg);

        ShoppingCartBuyDTO cart = queryCart(userId);
        int cartQuantityTotal = countTotalQuantity(cart);

        CartAddResponse resp = new CartAddResponse();
        resp.setAdded(true);
        resp.setCartQuantityTotal(cartQuantityTotal);
        log.info("cart.api.deleteItem success, userId={}, cartItemId={}, cartQuantityTotal={}",
                userId, cartItemId, cartQuantityTotal);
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
        ShoppingCartDTO dto = new ShoppingCartDTO();
        dto.setUserId(userId);
        dto.setProductId(productId);
        dto.setQuantity(quantity);

        Object raw = mallShoppingCartClient.addShoppingCart(dto);
        ApiResponse<Boolean> resp;
        if (raw == null || raw instanceof Boolean || isBooleanLikeString(raw)) {
            resp = ApiResponse.ok(true);
        } else {
            ApiResponse<Object> base = ClientResponseResolver.generic(raw, objectMapper, "CART_ADD_FAILED", "加入购物车失败", true);
            resp = base != null && base.isSuccess()
                    ? ApiResponse.ok(true)
                    : ApiResponse.fail(base != null ? base.getCode() : "CART_ADD_FAILED", base != null ? base.getMessage() : "加入购物车失败");
        }
        boolean ok = resp.isSuccess();
        log.info("cart.service.add result, userId={}, productId={}, quantity={}, ok={}, code={}",
                userId, productId, quantity, ok, resp.getCode());
        return resp;
    }

    private boolean isBooleanLikeString(Object raw) {
        if (!(raw instanceof String s)) {
            return false;
        }
        String v = s.trim().toLowerCase();
        return "true".equals(v) || "false".equals(v);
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
        log.info("cart.service.update result, userId={}, cartItemId={}, quantity={}, ok={}, code={}",
                userId, cartItemId, quantity, ok, resp != null ? resp.getCode() : null);
        return resp == null ? ApiResponse.fail("CART_UPDATE_FAILED", "修改购物车数量失败（空响应）") : resp;
    }

    /**
     * 更新购物车条目数量（严格模式）
     *
     * 兼容外部购物车服务在不同版本中暴露的两个更新接口；优先调用主更新接口，失败时降级调用数量更新接口。
     *
     * @param userId     用户ID
     * @param cartItemId 购物车条目ID
     * @param quantity   目标数量
     * @return 统一响应，包含成功状态与错误码/错误信息
     */
    public ApiResponse<Boolean> updateCartItemQuantityStrictDetailed(Long userId, Long cartItemId, Integer quantity) {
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
                log.warn("cart.service.update.strict failed, userId={}, cartItemId={}", userId, cartItemId);
                return ApiResponse.fail("CART_UPDATE_FAILED", "修改购物车数量失败");
            }
        }
        ApiResponse<Boolean> resp = toApiResponse(raw, "CART_UPDATE_FAILED", "修改购物车数量失败", true);
        boolean ok = resp != null && resp.isSuccess();
        log.info("cart.service.update.strict result, userId={}, cartItemId={}, quantity={}, ok={}, code={}",
                userId, cartItemId, quantity, ok, resp != null ? resp.getCode() : null);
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
        Object raw = tryDeleteShoppingCart(List.of(cartItemId));
        ApiResponse<Boolean> resp = toDeleteApiResponse(raw, "CART_DELETE_FAILED", "删除购物车商品失败");
        boolean ok = resp != null && resp.isSuccess();
        log.info("cart.service.delete result, userId={}, cartItemId={}, ok={}, code={}",
                userId, cartItemId, ok, resp != null ? resp.getCode() : null);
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
        log.info("cart.service.delete.fallback result, userId={}, cartItemId={}, ok={}, code={}",
                userId, cartItemId, ok2, resp2 != null ? resp2.getCode() : null);
        return resp2 == null ? ApiResponse.fail("CART_DELETE_FAILED", "删除购物车商品失败（空响应）") : resp2;
    }

    /**
     * 批量删除购物车条目（面向接口层）
     * 上游接口要求传入购物车条目ID集合，不支持实体入参
     *
     * @param ids 购物车条目ID集合
     * @return 影响行数（兼容上游返回）
     */
    public int deleteShoppingCart(List<Long> ids) {
        AssertUtil.notEmpty(ids, HttpStatus.OK, "INVALID_CART_ITEM_ID", "购物车条目ID不合法");
        List<Long> normalizedIds = ids.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        AssertUtil.notEmpty(normalizedIds, HttpStatus.OK, "INVALID_CART_ITEM_ID", "购物车条目ID不合法");
        Object raw = tryDeleteShoppingCart(normalizedIds);
        ApiResponse<Integer> resp = ClientResponseResolver.rows(raw, objectMapper, "CART_DELETE_FAILED", "删除购物车商品失败", true);
        AssertUtil.isTrue(resp != null && resp.isSuccess(), HttpStatus.OK,
                resp != null ? resp.getCode() : "CART_DELETE_FAILED",
                resp != null ? resp.getMessage() : "删除购物车商品失败");
        Integer rows = resp != null ? resp.getData() : null;
        return rows != null ? rows : 0;
    }

    /**
     * 查询购物车详情
     *
     * @param userId 用户ID
     * @return 购物车实体
     */
    public ShoppingCartBuyDTO queryCart(Long userId) {
        ShoppingCartConditionDTO conditionDTO = new ShoppingCartConditionDTO();
        conditionDTO.setUserId(userId);
        Object raw = mallShoppingCartClient.getShoppingCartProduct(conditionDTO);
        ApiResponse<ShoppingCartBuyDTO> resp = ClientResponseResolver.data(raw, objectMapper, ShoppingCartBuyDTO.class,
                "CART_QUERY_FAILED", "查询购物车失败", true);
        AssertUtil.isTrue(resp != null && resp.isSuccess(), HttpStatus.OK,
                resp != null ? resp.getCode() : "CART_QUERY_FAILED",
                resp != null ? resp.getMessage() : "查询购物车失败");
        ShoppingCartBuyDTO cart = resp != null ? resp.getData() : null;
        log.info("cart.service.query result, userId={}, totalQuantity={}", userId, countTotalQuantity(cart));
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
        return ClientResponseResolver.delete(raw, objectMapper, defaultCode, defaultMessage);
    }

    private ApiResponse<Boolean> toApiResponse(Object raw, String defaultCode, String defaultMessage, boolean treatEmptyAsSuccess) {
        return ClientResponseResolver.okBoolean(raw, objectMapper, defaultCode, defaultMessage, treatEmptyAsSuccess);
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
        AssertUtil.hasText(raw, HttpStatus.OK, code, message);
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            AssertUtil.fail(HttpStatus.OK, code, message);
            return null;
        }
    }
}
