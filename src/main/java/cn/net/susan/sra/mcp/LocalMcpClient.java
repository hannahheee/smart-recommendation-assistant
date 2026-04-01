package cn.net.susan.sra.mcp;

import cn.net.susan.sra.domain.ApiResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import cn.net.susan.sra.mcp.server.McpServer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 本地 MCP 客户端。
 * <p>
 * 在应用进程内维护 MCP 服务注册表，并将“serverName + toolName + arguments”路由到对应 {@link McpServer} 实现。
 */
@Component
@Slf4j
public class LocalMcpClient {

    private final Map<String, McpServer> serverRegistry = new LinkedHashMap<>();

    /**
     * 从 Spring 容器注入的 MCP 服务列表初始化注册表。
     *
     * @param servers MCP 服务实现列表
     */
    public LocalMcpClient(List<McpServer> servers) {
        if (servers != null) {
            for (McpServer server : servers) {
                if (server == null || server.serverName() == null || server.serverName().isBlank()) {
                    continue;
                }
                serverRegistry.put(server.serverName().trim(), server);
            }
        }
    }

    /**
     * 调用指定服务上的工具。
     *
     * @param serverName 服务名
     * @param toolName   工具名
     * @param arguments  工具参数（可为空）
     * @return 工具调用结果；当服务名缺失或服务未注册时返回标准失败响应
     */
    public ApiResponse<Object> invoke(String serverName, String toolName, Map<String, Object> arguments) {
        long start = System.currentTimeMillis();
        String s = serverName == null ? "" : serverName.trim();
        if (s.isEmpty()) {
            log.warn("mcp.client.invoke invalid_server_name, toolName={}", toolName);
            return ApiResponse.fail("MCP_SERVER_REQUIRED", "MCP 服务名不能为空");
        }
        McpServer server = serverRegistry.get(s);
        if (server == null) {
            log.warn("mcp.client.invoke server_not_found, serverName={}, toolName={}", s, toolName);
            return ApiResponse.fail("MCP_SERVER_NOT_FOUND", "未找到 MCP 服务：" + s);
        }
        Map<String, Object> args = arguments == null ? Map.of() : arguments;
        log.info("mcp.client.invoke start, serverName={}, toolName={}, argCount={}", s, toolName, args.size());
        ApiResponse<Object> response = server.invoke(toolName, args);
        long cost = System.currentTimeMillis() - start;
        String code = response == null ? "MCP_EMPTY_RESPONSE" : response.getCode();
        boolean success = response != null && response.isSuccess();
        log.info("mcp.client.invoke done, serverName={}, toolName={}, success={}, code={}, costMs={}",
                s, toolName, success, code, cost);
        return response;
    }
}
