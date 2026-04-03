package cn.net.susan.sra.tool;

import cn.net.susan.sra.client.dto.OrderEvaluateProductItemDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.mcp.LocalMcpClient;
import cn.net.susan.sra.mcp.server.OrderMcpServer;
import cn.net.susan.sra.mcp.McpToolSupport;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class McpOrderTools {

    private final LocalMcpClient localMcpClient;
    private final OrderTools orderTools;

    @Value("${sra.mcp.order.fallback-local:true}")
    private boolean fallbackLocal;

    public McpOrderTools(LocalMcpClient localMcpClient, OrderTools orderTools) {
        this.localMcpClient = localMcpClient;
        this.orderTools = orderTools;
    }

    @Tool(description = "根据购物车选中商品提交订单。参数：userId。返回 ApiResponse：success、code、message、data(订单号或订单ID)。")
    public ApiResponse<String> submitOrderFromSelectedCartItemsDetailed(Long userId) {
        ApiResponse<Object> response = invoke("submitOrderFromSelectedCartItemsDetailed", McpToolSupport.mapOf("userId", userId));
        if (isSuccess(response)) {
            return castStringResponse(response);
        }
        if (fallbackLocal) {
            log.warn("mcp.order.fallback submitOrderFromSelectedCartItemsDetailed, userId={}, code={}", userId, McpToolSupport.responseCode(response));
            return orderTools.submitOrderFromSelectedCartItemsDetailed(userId);
        }
        return castStringResponse(response);
    }

    @Tool(description = "根据购物车条目ID列表提交订单。参数：userId、cartItemIds。返回 ApiResponse：success、code、message、data(订单号或订单ID)。")
    public ApiResponse<String> submitOrderDetailed(Long userId, List<String> cartItemIds) {
        ApiResponse<Object> response = invoke("submitOrderDetailed", McpToolSupport.mapOf("userId", userId, "cartItemIds", cartItemIds));
        if (isSuccess(response)) {
            return castStringResponse(response);
        }
        if (fallbackLocal) {
            log.warn("mcp.order.fallback submitOrderDetailed, userId={}, code={}", userId, McpToolSupport.responseCode(response));
            return orderTools.submitOrderDetailed(userId, cartItemIds);
        }
        return castStringResponse(response);
    }

    @Tool(description = "查询我的订单。参数：userId、pageNo、pageSize。返回 ApiResponse：success、code、message、data(订单列表/分页数据)。")
    public ApiResponse<Object> queryMyOrdersDetailed(Long userId, Integer pageNo, Integer pageSize) {
        ApiResponse<Object> response = invoke("queryMyOrdersDetailed", McpToolSupport.mapOf("userId", userId, "pageNo", pageNo, "pageSize", pageSize));
        if (isSuccess(response) || !fallbackLocal) {
            return response;
        }
        log.warn("mcp.order.fallback queryMyOrdersDetailed, userId={}, pageNo={}, pageSize={}, code={}",
                userId, pageNo, pageSize, McpToolSupport.responseCode(response));
        return orderTools.queryMyOrdersDetailed(userId, pageNo, pageSize);
    }

    @Tool(description = "取消订单。参数：userId、orderCode。返回 ApiResponse：success、code、message、data(取消结果)。")
    public ApiResponse<Object> cancelOrderDetailed(Long userId, String orderCode) {
        ApiResponse<Object> response = invoke("cancelOrderDetailed", McpToolSupport.mapOf("userId", userId, "orderCode", orderCode));
        if (isSuccess(response) || !fallbackLocal) {
            return response;
        }
        log.warn("mcp.order.fallback cancelOrderDetailed, userId={}, orderCode={}, code={}", userId, orderCode, McpToolSupport.responseCode(response));
        return orderTools.cancelOrderDetailed(userId, orderCode);
    }

    @Tool(description = "确认收货。参数：userId、orderCode。返回 ApiResponse：success、code、message、data(确认收货结果)。")
    public ApiResponse<Object> receiveOrderDetailed(Long userId, String orderCode) {
        ApiResponse<Object> response = invoke("receiveOrderDetailed", McpToolSupport.mapOf("userId", userId, "orderCode", orderCode));
        if (isSuccess(response) || !fallbackLocal) {
            return response;
        }
        log.warn("mcp.order.fallback receiveOrderDetailed, userId={}, orderCode={}, code={}", userId, orderCode, McpToolSupport.responseCode(response));
        return orderTools.receiveOrderDetailed(userId, orderCode);
    }

    @Tool(description = "申请售后。参数：userId、orderCode、afterSaleType(ONLY_REFUND仅退款/RETURN_REFUND退货退款)、reason。返回 ApiResponse：success、code、message、data(申请结果)。")
    public ApiResponse<Object> applyAfterSaleDetailed(Long userId, String orderCode, String afterSaleType, String reason) {
        ApiResponse<Object> response = invoke(
                "applyAfterSaleDetailed",
                McpToolSupport.mapOf("userId", userId, "orderCode", orderCode, "afterSaleType", afterSaleType, "reason", reason)
        );
        if (isSuccess(response) || !fallbackLocal) {
            return response;
        }
        log.warn("mcp.order.fallback applyAfterSaleDetailed, userId={}, orderCode={}, afterSaleType={}, code={}",
                userId, orderCode, afterSaleType, McpToolSupport.responseCode(response));
        return orderTools.applyAfterSaleDetailed(userId, orderCode, afterSaleType, reason);
    }

    @Tool(description = "检查订单是否符合退货条件。参数：userId、orderCode、reasonType(QUALITY_ISSUE/USER_REASON等)。返回 ApiResponse：success、code、message、data(true/false)。")
    public ApiResponse<Object> checkOrderEligibleForReturnDetailed(Long userId, String orderCode, String reasonType) {
        ApiResponse<Object> response = invoke(
                "checkOrderEligibleForReturnDetailed",
                McpToolSupport.mapOf("userId", userId, "orderCode", orderCode, "reasonType", reasonType)
        );
        if (isSuccess(response) || !fallbackLocal) {
            return response;
        }
        log.warn("mcp.order.fallback checkOrderEligibleForReturnDetailed, userId={}, orderCode={}, code={}",
                userId, orderCode, McpToolSupport.responseCode(response));
        return orderTools.checkOrderEligibleForReturnDetailed(userId, orderCode, reasonType);
    }

    @Tool(description = "提交退货申请。参数：userId、orderCode、type(QUALITY_ISSUE/USER_REASON等)、desc。返回 ApiResponse：success、code、message、data(申请结果)。")
    public ApiResponse<Object> submitReturnRequestDetailed(Long userId, String orderCode, String type, String desc) {
        ApiResponse<Object> response = invoke(
                "submitReturnRequestDetailed",
                McpToolSupport.mapOf("userId", userId, "orderCode", orderCode, "type", type, "desc", desc)
        );
        if (isSuccess(response) || !fallbackLocal) {
            return response;
        }
        log.warn("mcp.order.fallback submitReturnRequestDetailed, userId={}, orderCode={}, type={}, code={}",
                userId, orderCode, type, McpToolSupport.responseCode(response));
        return orderTools.submitReturnRequestDetailed(userId, orderCode, type, desc);
    }

    @Tool(description = "提交订单商品评价。参数：userId、orderCode、score(1~5)、content、anonymous、itemReviews。返回 ApiResponse：success、code、message、data(评价结果)。")
    public ApiResponse<Object> submitOrderReviewDetailed(
            Long userId,
            String orderCode,
            Integer score,
            String content,
            Boolean anonymous,
            List<OrderEvaluateProductItemDTO> itemReviews
    ) {
        ApiResponse<Object> response = invoke(
                "submitOrderReviewDetailed",
                McpToolSupport.mapOf(
                        "userId", userId,
                        "orderCode", orderCode,
                        "score", score,
                        "content", content,
                        "anonymous", anonymous,
                        "itemReviews", itemReviews
                )
        );
        if (isSuccess(response) || !fallbackLocal) {
            return response;
        }
        log.warn("mcp.order.fallback submitOrderReviewDetailed, userId={}, orderCode={}, code={}",
                userId, orderCode, McpToolSupport.responseCode(response));
        return orderTools.submitOrderReviewDetailed(userId, orderCode, score, content, anonymous, itemReviews);
    }

    private ApiResponse<Object> invoke(String toolName, Map<String, Object> arguments) {
        return McpToolSupport.invoke(localMcpClient, OrderMcpServer.SERVER_NAME, toolName, arguments);
    }

    private boolean isSuccess(ApiResponse<?> response) {
        return response != null && response.isSuccess();
    }

    private ApiResponse<String> castStringResponse(ApiResponse<Object> response) {
        ApiResponse<String> result = new ApiResponse<>();
        if (response == null) {
            result.setSuccess(false);
            result.setCode("MCP_EMPTY_RESPONSE");
            result.setMessage("MCP 调用失败");
            result.setData(null);
            return result;
        }
        result.setSuccess(response.isSuccess());
        result.setCode(response.getCode());
        result.setMessage(response.getMessage());
        Object data = response.getData();
        result.setData(data == null ? null : String.valueOf(data));
        return result;
    }

}
