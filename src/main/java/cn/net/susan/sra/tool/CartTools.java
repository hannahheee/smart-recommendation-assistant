package cn.net.susan.sra.tool;

import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.service.CartService;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * 工具函数：CartTools
 */
@Component
@Slf4j
public class CartTools {

    private static final Pattern PRODUCT_ID_PATTERN = Pattern.compile("(\\d+)");

    private final CartService cartService;

    /**
     * 执行 CartTools
     *
     * @param cartService 参数
     */
    public CartTools(CartService cartService) {
        this.cartService = cartService;
    }

    /**
     * 新增ShoppingCart
     *
     * @param userId    参数
     * @param productId 参数
     * @param quantity  参数
     * @return 返回值
     */
    @Tool(description = "加入购物车。参数：userId、productId、quantity。返回是否成功。")
    public boolean addShoppingCart(Long userId, String productId, Integer quantity) {
        Long parsedProductId = parseProductId(productId);
        if (parsedProductId == null) {
            log.warn("cart.tool.add parse_failed, userId={}, productIdRaw={}, quantity={}", userId, productId, quantity);
            return false;
        }
        int q = quantity == null ? 1 : Math.max(quantity, 1);
        log.info("cart.tool.add start, userId={}, productIdRaw={}, productId={}, quantity={}",
                userId, productId, parsedProductId, q);
        return cartService.addToCart(userId, parsedProductId, q);
    }

    /**
     * 新增ShoppingCartDetailed
     *
     * @param userId    参数
     * @param productId 参数
     * @param quantity  参数
     * @return 返回值
     */
    @Tool(description = "加入购物车并返回结构化结果。参数：userId、productId、quantity。返回 ApiResponse：success、code、message、data(商品ID)。")
    public ApiResponse<Long> addShoppingCartDetailed(Long userId, String productId, Integer quantity) {
        Long parsedProductId = parseProductId(productId);
        if (parsedProductId == null) {
            log.warn("cart.tool.addDetailed parse_failed, userId={}, productIdRaw={}, quantity={}", userId, productId, quantity);
            return ApiResponse.fail("INVALID_PRODUCT_ID", "商品ID解析失败，请使用纯数字商品ID（例如：1001）");
        }
        int q = quantity == null ? 1 : Math.max(quantity, 1);
        log.info("cart.tool.addDetailed start, userId={}, productIdRaw={}, productId={}, quantity={}",
                userId, productId, parsedProductId, q);
        ApiResponse<Boolean> resp = cartService.addToCartDetailed(userId, parsedProductId, q);
        if (resp == null || !resp.isSuccess()) {
            String code = resp != null ? resp.getCode() : "CART_ADD_FAILED";
            String message = resp != null ? resp.getMessage() : "加入购物车失败";
            return ApiResponse.fail(code, message);
        }
        return ApiResponse.ok(parsedProductId);
    }

    /**
     * 查询ShoppingCart
     *
     * @param userId 参数
     * @return 返回值
     */
    @Tool(description = "查询购物车列表。参数：userId。返回购物车聚合结构。")
    public ShoppingCartBuyDTO queryShoppingCart(Long userId) {
        return cartService.queryCart(userId);
    }

    /**
     * 更新CartItemQuantityDetailed
     *
     * @param userId     参数
     * @param cartItemId 参数
     * @param quantity   参数
     * @return 返回值
     */
    @Tool(description = "修改购物车条目数量。参数：userId、cartItemId、quantity。返回 ApiResponse：success、code、message、data(是否成功)。")
    public ApiResponse<Boolean> updateCartItemQuantityDetailed(Long userId, String cartItemId, Integer quantity) {
        Long parsedCartItemId = parseProductId(cartItemId);
        if (parsedCartItemId == null) {
            log.warn("cart.tool.updateQuantity parse_failed, userId={}, cartItemIdRaw={}, quantity={}", userId, cartItemId, quantity);
            return ApiResponse.fail("INVALID_CART_ITEM_ID", "购物车条目ID解析失败，请使用纯数字条目ID");
        }
        int q = quantity == null ? 1 : Math.max(quantity, 1);
        log.info("cart.tool.updateQuantity start, userId={}, cartItemIdRaw={}, cartItemId={}, quantity={}",
                userId, cartItemId, parsedCartItemId, q);
        return cartService.updateCartItemQuantityDetailed(userId, parsedCartItemId, q);
    }

    /**
     * 删除CartItemDetailed
     *
     * @param userId     参数
     * @param cartItemId 参数
     * @return 返回值
     */
    @Tool(description = "删除购物车条目。参数：userId、cartItemId。返回 ApiResponse：success、code、message、data(是否成功)。")
    public ApiResponse<Boolean> deleteCartItemDetailed(Long userId, String cartItemId) {
        Long parsedCartItemId = parseProductId(cartItemId);
        if (parsedCartItemId == null) {
            log.warn("cart.tool.delete parse_failed, userId={}, cartItemIdRaw={}", userId, cartItemId);
            return ApiResponse.fail("INVALID_CART_ITEM_ID", "购物车条目ID解析失败，请使用纯数字条目ID");
        }
        log.info("cart.tool.delete start, userId={}, cartItemIdRaw={}, cartItemId={}", userId, cartItemId, parsedCartItemId);
        return cartService.deleteCartItemDetailed(userId, parsedCartItemId);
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
}
