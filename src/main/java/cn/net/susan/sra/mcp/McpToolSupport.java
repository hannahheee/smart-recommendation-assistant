package cn.net.susan.sra.mcp;

import cn.net.susan.sra.domain.ApiResponse;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP 工具调用辅助方法集合。
 * <p>
 * 主要用于屏蔽调用方对 {@link LocalMcpClient} 的重复样板代码，并提供统一的失败码与简单的 Map 构造能力。
 */
public final class McpToolSupport {

    private McpToolSupport() {
    }

    /**
     * 通过本地 MCP 客户端调用指定服务的工具。
     *
     * @param localMcpClient 本地 MCP 客户端
     * @param serverName     MCP 服务名
     * @param toolName       工具名
     * @param arguments      工具参数
     * @return 工具调用结果；当底层返回为空时返回标准失败响应
     */
    public static ApiResponse<Object> invoke(LocalMcpClient localMcpClient, String serverName, String toolName, Map<String, Object> arguments) {
        ApiResponse<Object> response = localMcpClient.invoke(serverName, toolName, arguments);
        if (response != null) {
            return response;
        }
        return ApiResponse.fail("MCP_CALL_FAILED", "MCP 调用失败");
    }

    /**
     * 提取响应码。
     *
     * @param response 响应对象
     * @return 响应码；当响应为空或响应码为空白时返回 {@code MCP_EMPTY_RESPONSE}
     */
    public static String responseCode(ApiResponse<?> response) {
        if (response == null || response.getCode() == null || response.getCode().isBlank()) {
            return "MCP_EMPTY_RESPONSE";
        }
        return response.getCode();
    }

    /**
     * 以 key/value 形式构造 Map。
     * <p>
     * 仅接受字符串 key；当 value 为 null 时跳过该项；当 entries 为奇数时忽略最后一个孤立元素。
     *
     * @param entries 交替出现的 key/value
     * @return 构造后的 Map（非空）
     */
    public static Map<String, Object> mapOf(Object... entries) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (entries == null || entries.length == 0) {
            return map;
        }
        for (int i = 0; i + 1 < entries.length; i += 2) {
            Object key = entries[i];
            Object value = entries[i + 1];
            if (!(key instanceof String stringKey)) {
                continue;
            }
            if (value == null) {
                continue;
            }
            map.put(stringKey, value);
        }
        return map;
    }
}
