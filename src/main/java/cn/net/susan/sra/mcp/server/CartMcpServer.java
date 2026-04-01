package cn.net.susan.sra.mcp.server;

import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.mcp.McpServerSupport;
import cn.net.susan.sra.tool.CartTools;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 购物车域 MCP 服务。
 * <p>
 * 将 MCP 工具调用路由到 {@link CartTools}，并对入参做基础类型解析与统一响应封装。
 * <p>
 * 支持的工具：
 * <ul>
 *   <li>{@code queryShoppingCart}：查询购物车</li>
 *   <li>{@code addShoppingCartDetailed}：加入购物车</li>
 *   <li>{@code updateCartItemQuantityDetailed}：修改购物车条目数量</li>
 *   <li>{@code deleteCartItemDetailed}：删除购物车条目</li>
 * </ul>
 */
@Component
public class CartMcpServer implements McpServer {

    public static final String SERVER_NAME = "cart-center";

    private final CartTools cartTools;

    /**
     * 构造购物车 MCP 服务。
     *
     * @param cartTools 购物车工具集
     */
    public CartMcpServer(CartTools cartTools) {
        this.cartTools = cartTools;
    }

    /**
     * 返回当前 MCP 服务名。
     *
     * @return 服务名
     */
    @Override
    public String serverName() {
        return SERVER_NAME;
    }

    /**
     * 调用购物车域工具。
     *
     * @param toolName  工具名
     * @param arguments 入参（可为空）。常用字段：userId、productId、quantity、cartItemId
     * @return 工具调用结果
     */
    @Override
    public ApiResponse<Object> invoke(String toolName, Map<String, Object> arguments) {
        String name = McpServerSupport.normalizeToolName(toolName);
        if (name.isEmpty()) {
            return McpServerSupport.missingToolName();
        }
        Map<String, Object> args = McpServerSupport.normalizeArguments(arguments);
        return switch (name) {
            case "queryShoppingCart" -> ApiResponse.ok(queryShoppingCart(args));
            case "addShoppingCartDetailed" ->
                    McpServerSupport.toObject(cartTools.addShoppingCartDetailed(McpServerSupport.asLong(args.get("userId")), McpServerSupport.asString(args.get("productId")), McpServerSupport.asInt(args.get("quantity"))));
            case "updateCartItemQuantityDetailed" ->
                    McpServerSupport.toObject(cartTools.updateCartItemQuantityDetailed(McpServerSupport.asLong(args.get("userId")), McpServerSupport.asString(args.get("cartItemId")), McpServerSupport.asInt(args.get("quantity"))));
            case "deleteCartItemDetailed" ->
                    McpServerSupport.toObject(cartTools.deleteCartItemDetailed(McpServerSupport.asLong(args.get("userId")), McpServerSupport.asString(args.get("cartItemId"))));
            default -> McpServerSupport.toolNotFound(name);
        };
    }

    private ShoppingCartBuyDTO queryShoppingCart(Map<String, Object> args) {
        return cartTools.queryShoppingCart(McpServerSupport.asLong(args.get("userId")));
    }
}
