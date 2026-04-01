package cn.net.susan.sra.mcp.server;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.mcp.McpServerSupport;
import cn.net.susan.sra.tool.ProductTools;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 商品域 MCP 服务。
 * <p>
 * 将 MCP 工具调用路由到 {@link ProductTools}，并对入参做基础类型解析与统一响应封装。
 * <p>
 * 支持的工具：
 * <ul>
 *   <li>{@code getProductStock}：查询商品库存</li>
 *   <li>{@code getProductPrice}：查询商品价格</li>
 *   <li>{@code getProductDetail}：查询商品详情</li>
 * </ul>
 */
@Component
public class ProductMcpServer implements McpServer {

    public static final String SERVER_NAME = "product-center";

    private final ProductTools productTools;

    /**
     * 构造商品 MCP 服务。
     *
     * @param productTools 商品工具集
     */
    public ProductMcpServer(ProductTools productTools) {
        this.productTools = productTools;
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
     * 调用商品域工具。
     *
     * @param toolName  工具名
     * @param arguments 入参（可为空）。需要包含字段：productId
     * @return 工具调用结果
     */
    @Override
    public ApiResponse<Object> invoke(String toolName, Map<String, Object> arguments) {
        String name = McpServerSupport.normalizeToolName(toolName);
        if (name.isEmpty()) {
            return McpServerSupport.missingToolName();
        }
        Long productId = McpServerSupport.asLong(arguments == null ? null : arguments.get("productId"));
        if (productId == null) {
            return ApiResponse.fail("MCP_PRODUCT_ID_REQUIRED", "商品ID不能为空");
        }
        return switch (name) {
            case "getProductStock" -> ApiResponse.ok(productTools.getProductStock(productId));
            case "getProductPrice" -> ApiResponse.ok(productTools.getProductPrice(productId));
            case "getProductDetail" -> ApiResponse.ok(productTools.getProductDetail(productId));
            default -> McpServerSupport.toolNotFound(name);
        };
    }
}
