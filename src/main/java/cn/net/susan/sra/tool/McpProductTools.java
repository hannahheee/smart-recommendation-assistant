package cn.net.susan.sra.tool;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.mcp.LocalMcpClient;
import cn.net.susan.sra.mcp.McpToolSupport;
import cn.net.susan.sra.mcp.server.ProductMcpServer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class McpProductTools {

    private final LocalMcpClient localMcpClient;
    private final ProductTools productTools;

    @Value("${sra.mcp.product.fallback-local:true}")
    private boolean fallbackLocal;

    public McpProductTools(LocalMcpClient localMcpClient, ProductTools productTools) {
        this.localMcpClient = localMcpClient;
        this.productTools = productTools;
    }

    @Tool(description = "根据商品ID查询实时库存")
    public Integer getProductStock(Long productId) {
        ApiResponse<Object> response = invoke("getProductStock", productId);
        if (isSuccess(response)) {
            return toInteger(response.getData(), 0);
        }
        if (fallbackLocal) {
            log.warn("mcp.product.fallback getProductStock, productId={}, code={}", productId, McpToolSupport.responseCode(response));
            return productTools.getProductStock(productId);
        }
        return 0;
    }

    @Tool(description = "根据商品ID查询实时价格")
    public String getProductPrice(Long productId) {
        ApiResponse<Object> response = invoke("getProductPrice", productId);
        if (isSuccess(response)) {
            Object data = response.getData();
            return data == null ? "Unknown" : String.valueOf(data);
        }
        if (fallbackLocal) {
            log.warn("mcp.product.fallback getProductPrice, productId={}, code={}", productId, McpToolSupport.responseCode(response));
            return productTools.getProductPrice(productId);
        }
        return "Unknown";
    }

    @Tool(description = "根据商品ID查询详细信息")
    public String getProductDetail(Long productId) {
        ApiResponse<Object> response = invoke("getProductDetail", productId);
        if (isSuccess(response)) {
            Object data = response.getData();
            return data == null ? "No detail found" : String.valueOf(data);
        }
        if (fallbackLocal) {
            log.warn("mcp.product.fallback getProductDetail, productId={}, code={}", productId, McpToolSupport.responseCode(response));
            return productTools.getProductDetail(productId);
        }
        return "No detail found";
    }

    private ApiResponse<Object> invoke(String toolName, Long productId) {
        return McpToolSupport.invoke(localMcpClient, ProductMcpServer.SERVER_NAME, toolName, McpToolSupport.mapOf("productId", productId));
    }

    private boolean isSuccess(ApiResponse<?> response) {
        return response != null && response.isSuccess();
    }

    private Integer toInteger(Object value, Integer defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        String s = String.valueOf(value).trim();
        if (s.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
