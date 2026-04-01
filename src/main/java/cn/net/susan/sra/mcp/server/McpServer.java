package cn.net.susan.sra.mcp.server;

import cn.net.susan.sra.domain.ApiResponse;
import java.util.Map;

/**
 * MCP 服务端抽象。
 * <p>
 * 用于在本地以“serverName + toolName + arguments”的方式统一路由到不同业务域的工具实现，
 * 并以统一的 {@link ApiResponse} 结构返回结果。
 */
public interface McpServer {
    /**
     * 返回 MCP 服务名，用于注册与路由。
     *
     * @return 服务名（非空、非空白）
     */
    String serverName();

    /**
     * 调用指定工具。
     *
     * @param toolName   工具名
     * @param arguments  工具参数（可为空）
     * @return 工具调用结果
     */
    ApiResponse<Object> invoke(String toolName, Map<String, Object> arguments);
}
