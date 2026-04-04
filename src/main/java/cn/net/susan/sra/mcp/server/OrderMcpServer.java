package cn.net.susan.sra.mcp.server;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.mcp.McpServerSupport;
import cn.net.susan.sra.tool.OrderTools;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 订单域 MCP 服务。
 * <p>
 * 将 MCP 工具调用路由到 {@link OrderTools}，并对入参做基础类型解析与统一响应封装。
 * <p>
 * 支持的工具：
 * <ul>
 *   <li>{@code submitOrderFromSelectedCartItemsDetailed}：从已选购物车条目下单</li>
 *   <li>{@code submitOrderDetailed}：从指定购物车条目下单</li>
 *   <li>{@code queryMyOrdersDetailed}：查询我的订单</li>
 *   <li>{@code cancelOrderDetailed}：取消订单</li>
 *   <li>{@code receiveOrderDetailed}：确认收货</li>
 *   <li>{@code applyAfterSaleDetailed}：申请售后</li>
 * </ul>
 */
@Component
public class OrderMcpServer implements McpServer {

    public static final String SERVER_NAME = "order-center";

    private final OrderTools orderTools;

    /**
     * 构造订单 MCP 服务。
     *
     * @param orderTools 订单工具集
     */
    public OrderMcpServer(OrderTools orderTools) {
        this.orderTools = orderTools;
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
     * 调用订单域工具。
     *
     * @param toolName  工具名
     * @param arguments 入参（可为空）。常用字段：userId、orderCode、pageNo、pageSize、cartItemIds、afterSaleType、reason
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
            case "submitOrderFromSelectedCartItemsDetailed" ->
                    McpServerSupport.toObject(orderTools.submitOrderFromSelectedCartItemsDetailed(McpServerSupport.asLong(args.get("userId"))));
            case "submitOrderDetailed" ->
                    McpServerSupport.toObject(orderTools.submitOrderDetailed(McpServerSupport.asLong(args.get("userId")), McpServerSupport.asStringList(args.get("cartItemIds"))));
            case "queryMyOrdersDetailed" ->
                    McpServerSupport.toObject(orderTools.queryMyOrdersDetailed(McpServerSupport.asLong(args.get("userId")), McpServerSupport.asInt(args.get("pageNo")), McpServerSupport.asInt(args.get("pageSize"))));
            case "cancelOrderDetailed" ->
                    McpServerSupport.toObject(orderTools.cancelOrderDetailed(McpServerSupport.asLong(args.get("userId")), McpServerSupport.asString(args.get("orderCode"))));
            case "receiveOrderDetailed" ->
                    McpServerSupport.toObject(orderTools.receiveOrderDetailed(McpServerSupport.asLong(args.get("userId")), McpServerSupport.asString(args.get("orderCode"))));
            case "applyAfterSaleDetailed" ->
                    McpServerSupport.toObject(orderTools.applyAfterSaleDetailed(
                            McpServerSupport.asLong(args.get("userId")),
                            McpServerSupport.asString(args.get("orderCode")),
                            McpServerSupport.asString(args.get("afterSaleType")),
                            McpServerSupport.asString(args.get("reason"))
                    ));
            case "checkOrderEligibleForReturnDetailed" ->
                    McpServerSupport.toObject(orderTools.checkOrderEligibleForReturnDetailed(
                            McpServerSupport.asLong(args.get("userId")),
                            McpServerSupport.asString(args.get("orderCode")),
                            McpServerSupport.asString(args.get("reasonType"))
                    ));
            case "submitReturnRequestDetailed" ->
                    McpServerSupport.toObject(orderTools.submitReturnRequestDetailed(
                            McpServerSupport.asLong(args.get("userId")),
                            McpServerSupport.asString(args.get("orderCode")),
                            McpServerSupport.asString(args.get("type")),
                            McpServerSupport.asString(args.get("desc"))
                    ));
            case "submitOrderReviewDetailed" ->
                    McpServerSupport.toObject(orderTools.submitOrderReviewDetailed(
                            McpServerSupport.asLong(args.get("userId")),
                            McpServerSupport.asString(args.get("orderCode")),
                            McpServerSupport.asInt(args.get("score")),
                            McpServerSupport.asString(args.get("content")),
                            args.get("anonymous") instanceof Boolean b ? b : null,
                            java.util.List.of()
                    ));
            default -> McpServerSupport.toolNotFound(name);
        };
    }
}
