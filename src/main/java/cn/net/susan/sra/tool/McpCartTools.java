package cn.net.susan.sra.tool;

import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.mcp.server.CartMcpServer;
import cn.net.susan.sra.mcp.LocalMcpClient;
import cn.net.susan.sra.mcp.McpToolSupport;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class McpCartTools {

    private final LocalMcpClient localMcpClient;
    private final CartTools cartTools;

    @Value("${sra.mcp.cart.fallback-local:true}")
    private boolean fallbackLocal;

    public McpCartTools(LocalMcpClient localMcpClient, CartTools cartTools) {
        this.localMcpClient = localMcpClient;
        this.cartTools = cartTools;
    }

    @Tool(description = "查询购物车列表。参数：userId。返回购物车聚合结构。")
    public ShoppingCartBuyDTO queryShoppingCart(Long userId) {
        ApiResponse<Object> response = invoke("queryShoppingCart", McpToolSupport.mapOf("userId", userId));
        if (isSuccess(response) && response.getData() instanceof ShoppingCartBuyDTO shoppingCartBuyDTO) {
            return shoppingCartBuyDTO;
        }
        if (fallbackLocal) {
            log.warn("mcp.cart.fallback queryShoppingCart, userId={}, code={}", userId, McpToolSupport.responseCode(response));
            return cartTools.queryShoppingCart(userId);
        }
        return null;
    }

    @Tool(description = "加入购物车并返回结构化结果。参数：userId、productId、quantity。返回 ApiResponse：success、code、message、data(商品ID)。")
    public ApiResponse<Long> addShoppingCartDetailed(Long userId, String productId, Integer quantity) {
        ApiResponse<Object> response = invoke("addShoppingCartDetailed", McpToolSupport.mapOf("userId", userId, "productId", productId, "quantity", quantity));
        if (isSuccess(response)) {
            return castLongResponse(response);
        }
        if (fallbackLocal) {
            log.warn("mcp.cart.fallback addShoppingCartDetailed, userId={}, productId={}, code={}", userId, productId, McpToolSupport.responseCode(response));
            return cartTools.addShoppingCartDetailed(userId, productId, quantity);
        }
        return castLongResponse(response);
    }

    @Tool(description = "修改购物车条目数量。参数：userId、cartItemId、quantity。返回 ApiResponse：success、code、message、data(是否成功)。")
    public ApiResponse<Boolean> updateCartItemQuantityDetailed(Long userId, String cartItemId, Integer quantity) {
        ApiResponse<Object> response = invoke("updateCartItemQuantityDetailed", McpToolSupport.mapOf("userId", userId, "cartItemId", cartItemId, "quantity", quantity));
        if (isSuccess(response)) {
            return castBooleanResponse(response);
        }
        if (fallbackLocal) {
            log.warn("mcp.cart.fallback updateCartItemQuantityDetailed, userId={}, cartItemId={}, code={}", userId, cartItemId, McpToolSupport.responseCode(response));
            return cartTools.updateCartItemQuantityDetailed(userId, cartItemId, quantity);
        }
        return castBooleanResponse(response);
    }

    @Tool(description = "删除购物车条目。参数：userId、cartItemId。返回 ApiResponse：success、code、message、data(是否成功)。")
    public ApiResponse<Boolean> deleteCartItemDetailed(Long userId, String cartItemId) {
        ApiResponse<Object> response = invoke("deleteCartItemDetailed", McpToolSupport.mapOf("userId", userId, "cartItemId", cartItemId));
        if (isSuccess(response)) {
            return castBooleanResponse(response);
        }
        if (fallbackLocal) {
            log.warn("mcp.cart.fallback deleteCartItemDetailed, userId={}, cartItemId={}, code={}", userId, cartItemId, McpToolSupport.responseCode(response));
            return cartTools.deleteCartItemDetailed(userId, cartItemId);
        }
        return castBooleanResponse(response);
    }

    private ApiResponse<Object> invoke(String toolName, Map<String, Object> arguments) {
        return McpToolSupport.invoke(localMcpClient, CartMcpServer.SERVER_NAME, toolName, arguments);
    }

    private boolean isSuccess(ApiResponse<?> response) {
        return response != null && response.isSuccess();
    }

    private ApiResponse<Long> castLongResponse(ApiResponse<Object> response) {
        ApiResponse<Long> result = new ApiResponse<>();
        if (response == null) {
            result.setSuccess(false);
            result.setCode("MCP_EMPTY_RESPONSE");
            result.setMessage("MCP 调用失败");
            result.setData(null);
            return result;
        }
        result.setSuccess(response.isSuccess());
        result.setCode(response.getCode());
        result.setMessage(response.getMessage());
        result.setData(toLong(response.getData()));
        return result;
    }

    private ApiResponse<Boolean> castBooleanResponse(ApiResponse<Object> response) {
        ApiResponse<Boolean> result = new ApiResponse<>();
        if (response == null) {
            result.setSuccess(false);
            result.setCode("MCP_EMPTY_RESPONSE");
            result.setMessage("MCP 调用失败");
            result.setData(false);
            return result;
        }
        result.setSuccess(response.isSuccess());
        result.setCode(response.getCode());
        result.setMessage(response.getMessage());
        result.setData(toBoolean(response.getData()));
        return result;
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        String s = String.valueOf(value).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Boolean toBoolean(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        return "true".equalsIgnoreCase(String.valueOf(value).trim());
    }

}
