package cn.net.susan.sra.tool;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.mcp.LocalMcpClient;
import java.lang.reflect.Field;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpProductToolsTest {

    @Mock
    private LocalMcpClient localMcpClient;

    @Mock
    private ProductTools productTools;

    private McpProductTools mcpProductTools;

    @BeforeEach
    void setUp() throws Exception {
        mcpProductTools = new McpProductTools(localMcpClient, productTools);
        Field field = McpProductTools.class.getDeclaredField("fallbackLocal");
        field.setAccessible(true);
        field.set(mcpProductTools, true);
    }

    @Test
    void should_return_mcp_stock_when_mcp_success() {
        when(localMcpClient.invoke(eq("product-center"), eq("getProductStock"), anyMap()))
                .thenReturn(ApiResponse.ok(88));

        Integer stock = mcpProductTools.getProductStock(1001L);

        assertEquals(88, stock);
        verify(localMcpClient).invoke(eq("product-center"), eq("getProductStock"), anyMap());
    }

    @Test
    void should_fallback_local_detail_when_mcp_failed() {
        when(localMcpClient.invoke(eq("product-center"), eq("getProductDetail"), anyMap()))
                .thenReturn(ApiResponse.fail("MCP_FAIL", "failed"));
        when(productTools.getProductDetail(1001L)).thenReturn("local-detail");

        String detail = mcpProductTools.getProductDetail(1001L);

        assertEquals("local-detail", detail);
        verify(productTools).getProductDetail(1001L);
    }
}
