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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpCartToolsTest {

    @Mock
    private LocalMcpClient localMcpClient;

    @Mock
    private CartTools cartTools;

    private McpCartTools mcpCartTools;

    @BeforeEach
    void setUp() throws Exception {
        mcpCartTools = new McpCartTools(localMcpClient, cartTools);
        Field field = McpCartTools.class.getDeclaredField("fallbackLocal");
        field.setAccessible(true);
        field.set(mcpCartTools, true);
    }

    @Test
    void should_return_mcp_result_when_add_cart_success() {
        when(localMcpClient.invoke(eq("cart-center"), eq("addShoppingCartDetailed"), anyMap()))
                .thenReturn(ApiResponse.ok(1001L));

        ApiResponse<Long> response = mcpCartTools.addShoppingCartDetailed(1L, "1001", 2);

        assertTrue(response.isSuccess());
        assertEquals(1001L, response.getData());
        verify(localMcpClient).invoke(eq("cart-center"), eq("addShoppingCartDetailed"), anyMap());
    }

    @Test
    void should_fallback_local_tool_when_mcp_delete_failed() {
        when(localMcpClient.invoke(eq("cart-center"), eq("deleteCartItemDetailed"), anyMap()))
                .thenReturn(ApiResponse.fail("MCP_FAIL", "failed"));
        when(cartTools.deleteCartItemDetailed(1L, "9001")).thenReturn(ApiResponse.ok(true));

        ApiResponse<Boolean> response = mcpCartTools.deleteCartItemDetailed(1L, "9001");

        assertTrue(response.isSuccess());
        assertEquals(true, response.getData());
        verify(cartTools).deleteCartItemDetailed(1L, "9001");
    }
}
