package cn.net.susan.sra.tool;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.mcp.LocalMcpClient;
import java.lang.reflect.Field;
import java.util.Map;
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
class McpOrderToolsTest {

    @Mock
    private LocalMcpClient localMcpClient;

    @Mock
    private OrderTools orderTools;

    private McpOrderTools mcpOrderTools;

    @BeforeEach
    void setUp() throws Exception {
        mcpOrderTools = new McpOrderTools(localMcpClient, orderTools);
        Field field = McpOrderTools.class.getDeclaredField("fallbackLocal");
        field.setAccessible(true);
        field.set(mcpOrderTools, true);
    }

    @Test
    void should_return_mcp_result_when_mcp_call_success() {
        ApiResponse<Object> mcpResponse = ApiResponse.ok("ORDER-1001");
        when(localMcpClient.invoke(eq("order-center"), eq("submitOrderFromSelectedCartItemsDetailed"), anyMap()))
                .thenReturn(mcpResponse);

        ApiResponse<String> response = mcpOrderTools.submitOrderFromSelectedCartItemsDetailed(1L);

        assertTrue(response.isSuccess());
        assertEquals("ORDER-1001", response.getData());
        verify(localMcpClient).invoke(eq("order-center"), eq("submitOrderFromSelectedCartItemsDetailed"), anyMap());
    }

    @Test
    void should_fallback_to_local_tool_when_mcp_call_failed() {
        when(localMcpClient.invoke(eq("order-center"), eq("cancelOrderDetailed"), anyMap()))
                .thenReturn(ApiResponse.fail("MCP_FAIL", "mcp failed"));
        when(orderTools.cancelOrderDetailed(1L, "T1001")).thenReturn(ApiResponse.ok(Map.of("done", true)));

        ApiResponse<Object> response = mcpOrderTools.cancelOrderDetailed(1L, "T1001");

        assertTrue(response.isSuccess());
        verify(orderTools).cancelOrderDetailed(1L, "T1001");
    }
}
