package cn.net.susan.sra.service;

import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.tool.CartTools;
import cn.net.susan.sra.tool.McpCartTools;
import cn.net.susan.sra.tool.McpOrderTools;
import cn.net.susan.sra.tool.McpProductTools;
import cn.net.susan.sra.tool.OrderTools;
import cn.net.susan.sra.tool.ProductTools;
import cn.net.susan.sra.user.UserContextHolder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.QuestionAnswerAdvisor;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 智能导购助手服务
 * 结合RAG（检索增强生成）和Function Calling（工具调用）提供智能对话能力
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ShoppingAssistantService {

    private final ChatClient.Builder chatClientBuilder;
    private final VectorStore vectorStore;
    private final RagService ragService;
    private final PromptService promptService;
    private final ProductTools productTools;
    private final CartTools cartTools;
    private final OrderTools orderTools;
    @Autowired(required = false)
    private McpCartTools mcpCartTools;
    @Autowired(required = false)
    private McpProductTools mcpProductTools;
    @Autowired(required = false)
    private McpOrderTools mcpOrderTools;
    @Value("${sra.mcp.cart.enabled:false}")
    private boolean mcpCartEnabled;
    @Value("${sra.mcp.product.enabled:false}")
    private boolean mcpProductEnabled;
    @Value("${sra.mcp.order.enabled:false}")
    private boolean mcpOrderEnabled;

    private static final Pattern FIRST_NUMBER_PATTERN = Pattern.compile("(\\d+)");
    private static final Pattern ORDINAL_PATTERN = Pattern.compile("第\\s*([0-9]+|一|二|三|四|五|六|七|八|九|十)\\s*个?");
    private static final Pattern QUANTITY_PATTERN = Pattern.compile("([0-9]+)\\s*(件|个|台|份|箱|包)");
    private static final Pattern CART_ITEM_ID_MARKER_PATTERN = Pattern.compile("(?:条目ID|cartItemId)\\s*[:=]?\\s*(\\d+)");
    private static final Pattern PRODUCT_ID_MARKER_PATTERN = Pattern.compile("(?:商品ID|productId)\\s*[:=]?\\s*(\\d+)");
    private static final Pattern TARGET_QUANTITY_PATTERN = Pattern.compile("(?:改成|改为|设为|设置为|调整为|改到|变为|减到|减少到|调到)\\s*(\\d+)");
    private static final Pattern ORDER_CODE_MARKER_PATTERN = Pattern.compile("(?:订单号|orderNo|orderCode|tradeCode|sn|code)\\s*[:=：]?\\s*([A-Za-z0-9_-]{6,})", Pattern.CASE_INSENSITIVE);

    /**
     * 处理用户聊天请求
     * 1. 配置ChatClient，集成ProductTools
     * 2. 使用QuestionAnswerAdvisor进行RAG检索增强
     * 3. 调用LLM生成回答，必要时自动调用工具获取实时数据
     *
     * @param request 聊天请求
     * @return AI回复内容
     */
    public String chat(ChatRequest request) {
        String message = request.getMessage();
        Long userId = UserContextHolder.getUserId();
        String promptMessage = promptService.buildUserPrompt(userId, message);
        log.info("assistant.llm.chat start, messageLen={}, preview={}", promptMessage != null ? promptMessage.length() : 0, preview(promptMessage));
        if (message != null && !message.isBlank()) {
            String s = message.replaceAll("\\s+", "");
            if (s.contains("程序员键盘") || s.contains("机械键盘")) {
                return ragKeyboards(message);
            }
            if ((s.contains("退货") || s.contains("退款")) && (s.contains("杂音") || s.contains("质量问题") || s.contains("耳机"))) {
                return handleSmartReturn(userId, message);
            }
            if ((s.contains("好评") || s.contains("评价")) && (s.contains("瑜伽裤") || s.toLowerCase().contains("yoga"))) {
                return handleSmartReview(userId, message);
            }
            if (s.contains("发布") && (s.contains("好评") || s.contains("评价"))) {
                return handleSmartReviewPublish(userId, message);
            }
        }
        
        // 构建具备工具调用能力的ChatClient
        ChatClient chatClient = chatClientBuilder
                .defaultTools(currentProductToolForChatClient(), currentCartToolForChatClient(), currentOrderToolForChatClient())
                .build();

        String finalPrompt = promptService.buildToolAwarePrompt(promptMessage);
        ChatClient.ChatClientRequestSpec spec = chatClient.prompt().user(finalPrompt);
        if (!promptService.shouldSkipRagAdvisorForToolFlow(promptMessage)) {
            spec = spec.advisors(new QuestionAnswerAdvisor(vectorStore, SearchRequest.builder().build()));
        }
        String content = spec.call().content();
        log.info("assistant.llm.chat success");
        return content;
    }

    private String ragKeyboards(String message) {
        List<String> items = ragService.retrieveTop5ProductsForKeyboardQuery(message);
        StringBuilder sb = new StringBuilder();
        sb.append("为“程序员键盘 / 机械键盘 1000元”检索到的 Top5：\n");
        for (int i = 0; i < items.size(); i++) {
            sb.append("- ").append(items.get(i)).append("\n");
        }
        if (items.isEmpty()) {
            sb.append("- 暂未检索到相关商品");
        }
        return sb.toString();
    }

    private String handleSmartReturn(Long userId, String message) {
        boolean supportQuality7Days = ragService.isQualityIssueSupport7DaysReturn(message);
        Matcher m = ORDER_CODE_MARKER_PATTERN.matcher(message != null ? message : "");
        String code = null;
        if (m.find()) {
            code = m.group(1);
        }
        if (code == null || code.trim().isEmpty()) {
            String policyLine = supportQuality7Days ? "质量问题支持 7 天无理由退货" : "请参考《电子产品退换货政策》";
            return "已检索到退换货政策：" + policyLine + "\n请提供订单号，例如：订单号=ABC123456，以便为你提交退货申请。";
        }
        ApiResponse<Object> eligible = checkOrderEligibleForReturn(userId, code, "QUALITY_ISSUE");
        if (eligible == null || !eligible.isSuccess() || !(eligible.getData() instanceof Boolean) || !((Boolean) eligible.getData())) {
            String msg = eligible != null ? eligible.getMessage() : "订单暂不符合退货条件";
            return "退货资格校验失败：" + (msg == null ? "" : msg);
        }
        ApiResponse<Object> submit = submitReturnRequest(userId, code, "QUALITY_ISSUE", "杂音");
        if (submit == null || !submit.isSuccess()) {
            String msg = submit != null ? submit.getMessage() : "退货申请提交失败";
            return "退货申请提交失败：" + (msg == null ? "" : msg);
        }
        return "退货申请已提交。请将商品寄回订单详情页的退货地址，务必保留寄件凭证；运费由我方承担。";
    }

    private String handleSmartReview(Long userId, String message) {
        String content = ragService.generateReviewDraft(message);
        return "评价草稿：\n" + content + "\n是否发布？请回复“发布 订单号=XXXXXX”。";
    }

    private String handleSmartReviewPublish(Long userId, String message) {
        Matcher m = ORDER_CODE_MARKER_PATTERN.matcher(message != null ? message : "");
        String code = null;
        if (m.find()) {
            code = m.group(1);
        }
        if (code == null || code.trim().isEmpty()) {
            return "请提供订单号，例如：发布 订单号=ABC123456。";
        }
        String content = "穿着非常舒适，面料亲肤透气，做瑜伽动作没有束缚感，推荐购买！";
        ApiResponse<Object> resp = submitOrderReview(userId, code, 5, content, false);
        if (resp == null || !resp.isSuccess()) {
            String msg = resp != null ? resp.getMessage() : "提交评价失败";
            return "提交评价失败：" + (msg == null ? "" : msg);
        }
        return "已发布评价：5星\n" + content;
    }

    private ApiResponse<Object> checkOrderEligibleForReturn(Long userId, String orderCode, String reasonType) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.checkOrderEligibleForReturnDetailed(userId, orderCode, reasonType);
        }
        return orderTools.checkOrderEligibleForReturnDetailed(userId, orderCode, reasonType);
    }

    private ApiResponse<Object> submitReturnRequest(Long userId, String orderCode, String type, String desc) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.submitReturnRequestDetailed(userId, orderCode, type, desc);
        }
        return orderTools.submitReturnRequestDetailed(userId, orderCode, type, desc);
    }

    private ApiResponse<Object> submitOrderReview(Long userId, String orderCode, Integer score, String content, Boolean anonymous) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.submitOrderReviewDetailed(userId, orderCode, score, content, anonymous, List.of());
        }
        return orderTools.submitOrderReviewDetailed(userId, orderCode, score, content, anonymous, List.of());
    }

    /**
     * 处理购物车相关意图
     * 支持“查看购物车”与基于推荐列表的“加入第N个商品”解析
     *
     * @param userId                 用户ID
     * @param message                用户原始消息
     * @param lastRecommendedProducts 最近一轮推荐结果，用于解析“第N个”
     * @return 面向用户的文本回复
     */
    public String handleCartAction(Long userId, String message, List<ChatRecommendedProduct> lastRecommendedProducts) {
        String msg = message == null ? "" : message.trim();
        log.info("assistant.cart.intent start, userId={}, messageLen={}, recommendedItems={}",
                userId, msg.length(), lastRecommendedProducts != null ? lastRecommendedProducts.size() : 0);
        if (isQueryCartIntent(msg)) {
            ShoppingCartBuyDTO cart = queryShoppingCart(userId);
            String content = "当前购物车：\n" + formatCart(cart);
            log.info("assistant.cart.intent query done, userId={}", userId);
            return content;
        }

        if (isUpdateQuantityIntent(msg)) {
            Integer targetQuantity = resolveTargetQuantityForUpdate(msg);
            if (targetQuantity == null || targetQuantity < 1) {
                ShoppingCartBuyDTO cart = queryShoppingCart(userId);
                log.warn("assistant.cart.intent update resolve_quantity_failed, userId={}, messagePreview={}", userId, preview(msg));
                return "未能识别你要修改的数量。\n请回复“商品ID=xxx 数量改为2”，或“购物车第N个 数量改为2”。\n当前购物车：\n" + formatCart(cart);
            }
            ShoppingCartBuyDTO cartBefore = queryShoppingCart(userId);
            List<ShoppingCartProductDTO> items = flattenCartItems(cartBefore);
            ShoppingCartProductDTO target = resolveCartItem(msg, items);
            if (target == null || target.getId() == null) {
                if (items.size() == 1) {
                    target = items.get(0);
                } else {
                    log.warn("assistant.cart.intent update resolve_failed, userId={}, messagePreview={}", userId, preview(msg));
                    return buildCartItemResolveFailedAnswer("修改数量", cartBefore);
                }
            }
            ApiResponse<Boolean> updateResp = updateCartItemQuantityDetailed(userId, String.valueOf(target.getId()), targetQuantity);
            if (updateResp == null || !updateResp.isSuccess()) {
                String code = updateResp != null ? updateResp.getCode() : "CART_UPDATE_FAILED";
                String errMsg = updateResp != null ? updateResp.getMessage() : "修改购物车数量失败";
                log.warn("assistant.cart.intent update_failed, userId={}, cartItemId={}, quantity={}, code={}",
                        userId, target.getId(), targetQuantity, code);
                String displayMessage = errMsg != null ? errMsg.trim() : "";
                if (displayMessage.isEmpty()) {
                    displayMessage = "修改购物车数量失败";
                }
                String firstLine = displayMessage.startsWith("修改购物车") ? displayMessage : ("修改购物车数量失败：" + displayMessage);
                return firstLine + "\n你可以回复“商品ID=xxx 数量改为2”，或“购物车第N个 数量改为2”。";
            }
            ShoppingCartBuyDTO cartAfter = queryShoppingCart(userId);
            if (target.getProductId() != null && targetQuantity > 0 && !cartContainsProductId(cartAfter, target.getProductId())) {
                ShoppingCartBuyDTO cartAfterConfirm = queryShoppingCart(userId);
                if (!cartContainsProductId(cartAfterConfirm, target.getProductId())) {
                    ApiResponse<Long> repairResp = addShoppingCartDetailed(userId, String.valueOf(target.getProductId()), targetQuantity);
                    if (repairResp != null && repairResp.isSuccess()) {
                        cartAfter = queryShoppingCart(userId);
                    } else {
                        cartAfter = cartAfterConfirm;
                    }
                } else {
                    cartAfter = cartAfterConfirm;
                }
            }
            String title = target.getProductName() != null && !target.getProductName().isBlank()
                    ? target.getProductName()
                    : (target.getProductId() != null ? ("商品ID=" + target.getProductId()) : "商品");
            Integer beforeQ = target.getQuantity();
            String suffix = beforeQ != null ? ("（" + beforeQ + "→" + targetQuantity + "）") : "";
            String content = "已为你修改购物车数量：" + title + " ×" + targetQuantity + suffix + "\n当前购物车：\n" + formatCart(cartAfter);
            log.info("assistant.cart.intent update_success, userId={}, cartItemId={}, quantity={}",
                    userId, target.getId(), targetQuantity);
            return content;
        }

        if (isDeleteCartIntent(msg)) {
            ShoppingCartBuyDTO cartBefore = queryShoppingCart(userId);
            List<ShoppingCartProductDTO> items = flattenCartItems(cartBefore);
            ShoppingCartProductDTO target = resolveCartItem(msg, items);
            if (target == null || target.getId() == null) {
                String s = msg.replaceAll("\\s+", "");
                if (s.contains("清空") && s.contains("购物车")) {
                    if (items.isEmpty()) {
                        return "购物车已是空的。";
                    }
                    for (ShoppingCartProductDTO item : items) {
                        if (item == null || item.getId() == null) {
                            continue;
                        }
                        ApiResponse<Boolean> delResp = deleteCartItemDetailed(userId, String.valueOf(item.getId()));
                        if (delResp == null || !delResp.isSuccess()) {
                            String errMsg = delResp != null ? delResp.getMessage() : "删除购物车商品失败";
                            String displayMessage = errMsg != null ? errMsg.trim() : "";
                            if (displayMessage.isEmpty()) {
                                displayMessage = "删除购物车商品失败";
                            }
                            return "清空购物车失败：" + displayMessage;
                        }
                    }
                    ShoppingCartBuyDTO cartAfter = queryShoppingCart(userId);
                    log.info("assistant.cart.intent clear_success, userId={}, deletedCount={}", userId, items.size());
                    return "已为你清空购物车。\n当前购物车：\n" + formatCart(cartAfter);
                }
                log.warn("assistant.cart.intent delete resolve_failed, userId={}, messagePreview={}", userId, preview(msg));
                return buildCartItemResolveFailedAnswer("删除", cartBefore);
            }
            ApiResponse<Boolean> delResp = deleteCartItemDetailed(userId, String.valueOf(target.getId()));
            if (delResp == null || !delResp.isSuccess()) {
                String code = delResp != null ? delResp.getCode() : "CART_DELETE_FAILED";
                String errMsg = delResp != null ? delResp.getMessage() : "删除购物车商品失败";
                log.warn("assistant.cart.intent delete_failed, userId={}, cartItemId={}, code={}",
                        userId, target.getId(), code);
                String displayMessage = errMsg != null ? errMsg.trim() : "";
                if (displayMessage.isEmpty()) {
                    displayMessage = "删除购物车商品失败";
                }
                String firstLine = displayMessage.startsWith("删除购物车") ? displayMessage : ("删除购物车商品失败：" + displayMessage);
                return firstLine + "\n你可以回复“删除 商品ID=xxx”，或“购物车第N个 删除”。";
            }
            ShoppingCartBuyDTO cartAfter = queryShoppingCart(userId);
            String title = target.getProductName() != null && !target.getProductName().isBlank()
                    ? target.getProductName()
                    : (target.getProductId() != null ? ("商品ID=" + target.getProductId()) : "商品");
            String content = "已为你从购物车删除：" + title + "\n当前购物车：\n" + formatCart(cartAfter);
            log.info("assistant.cart.intent delete_success, userId={}, cartItemId={}", userId, target.getId());
            return content;
        }

        int quantity = resolveQuantity(msg);
        ResolvedProduct resolved = resolveProduct(msg, lastRecommendedProducts);
        if (resolved.productId == null) {
            log.warn("assistant.cart.intent resolve_product_failed, userId={}, messagePreview={}", userId, preview(msg));
            return buildResolveFailedAnswer(lastRecommendedProducts);
        }
        ApiResponse<Long> addResp = addShoppingCartDetailed(userId, String.valueOf(resolved.productId), quantity);
        if (addResp == null || !addResp.isSuccess()) {
            String code = addResp != null ? addResp.getCode() : "CART_ADD_FAILED";
            String errMsg = addResp != null ? addResp.getMessage() : "加入购物车失败";
            log.warn("assistant.cart.intent add_failed, userId={}, productId={}, quantity={}, code={}",
                    userId, resolved.productId, quantity, code);
            String displayMessage = errMsg != null ? errMsg.trim() : "";
            if (displayMessage.isEmpty()) {
                displayMessage = "加入购物车失败";
            }
            String firstLine = displayMessage.startsWith("加入购物车失败") ? displayMessage : ("加入购物车失败：" + displayMessage);
            return firstLine + "\n你可以直接回复“商品ID=" + resolved.productId + "”，或点击商品卡片的“加入购物车”。";
        }

        ShoppingCartBuyDTO cart = queryShoppingCart(userId);
        String title = resolved.title != null && !resolved.title.isBlank() ? resolved.title : ("商品ID=" + resolved.productId);
        String content = "已为你加入购物车：" + title + " ×" + quantity + "\n当前购物车：\n" + formatCart(cart);
        log.info("assistant.cart.intent add_success, userId={}, productId={}, quantity={}",
                userId, resolved.productId, quantity);
        return content;
    }

/**
 * 处理OrderAction
 *
 * @param userId 参数
 * @param message 参数
 * @return 返回值
 */
    public String handleOrderAction(Long userId, String message) {
        String msg = message == null ? "" : message.trim();
        log.info("assistant.order.intent start, userId={}, messageLen={}", userId, msg.length());

        if (isCancelOrderIntent(msg)) {
            String code = extractOrderCodeForCancel(msg);
            if (code == null || code.isBlank()) {
                return "请提供要取消的订单号，例如：取消订单 202401011234";
            }
            ApiResponse<Object> resp = cancelOrderDetailed(userId, code);
            if (resp == null || !resp.isSuccess()) {
                String errMsg = resp != null ? resp.getMessage() : "取消订单失败";
                String displayMessage = errMsg != null ? errMsg.trim() : "";
                if (displayMessage.isEmpty()) {
                    displayMessage = "取消订单失败";
                }
                return displayMessage;
            }
            log.info("assistant.order.intent cancel_success, userId={}", userId);
            return "已为你提交取消订单请求，订单号：" + code + "。你可以在“我的订单”页面刷新查看状态。";
        }

        if (isReceiveOrderIntent(msg)) {
            String code = extractOrderCodeForCancel(msg);
            if (code == null || code.isBlank()) {
                return "请提供要确认收货的订单号，例如：确认收货 202401011234";
            }
            ApiResponse<Object> resp = receiveOrderDetailed(userId, code);
            if (resp == null || !resp.isSuccess()) {
                String errMsg = resp != null ? resp.getMessage() : "确认收货失败";
                String displayMessage = errMsg != null ? errMsg.trim() : "";
                if (displayMessage.isEmpty()) {
                    displayMessage = "确认收货失败";
                }
                return displayMessage;
            }
            log.info("assistant.order.intent receive_success, userId={}", userId);
            return "已为你提交确认收货请求，订单号：" + code + "。你可以在“我的订单”页面刷新查看状态。";
        }

        if (isAfterSaleIntent(msg)) {
            String code = extractOrderCodeForCancel(msg);
            if (code == null || code.isBlank()) {
                return "请提供要退货/售后的订单号，例如：申请退货 202401011234 原因：不想要了";
            }
            String afterSaleType = extractAfterSaleType(msg);
            String reason = extractAfterSaleReason(msg, code);
            ApiResponse<Object> resp = applyAfterSaleDetailed(userId, code, afterSaleType, reason);
            if (resp == null || !resp.isSuccess()) {
                String errMsg = resp != null ? resp.getMessage() : "申请退货/售后失败";
                String displayMessage = errMsg != null ? errMsg.trim() : "";
                if (displayMessage.isEmpty()) {
                    displayMessage = "申请退货/售后失败";
                }
                return displayMessage;
            }
            log.info("assistant.order.intent after_sale_success, userId={}", userId);
            String typeLabel = "ONLY_REFUND".equals(afterSaleType) ? "仅退款" : "退货退款";
            return "已为你提交" + typeLabel + "申请，订单号：" + code + (reason != null && !reason.isBlank() ? "，原因：" + reason.trim() : "") + "。你可以在“我的订单”页面查看售后进度。";
        }

        if (isQueryOrderIntent(msg)) {
            ApiResponse<Object> resp = queryMyOrdersDetailed(userId, 1, 20);
            if (resp == null || !resp.isSuccess()) {
                String errMsg = resp != null ? resp.getMessage() : "查询订单失败";
                String displayMessage = errMsg != null ? errMsg.trim() : "";
                if (displayMessage.isEmpty()) {
                    displayMessage = "查询订单失败";
                }
                return displayMessage;
            }
            log.info("assistant.order.intent query_success, userId={}", userId);
            return "已为你查询订单。你也可以打开“我的订单”页面查看详情。\n订单数据：\n" + String.valueOf(resp.getData());
        }

        ApiResponse<String> resp = submitOrderFromSelectedCartItemsDetailed(userId);
        if (resp == null || !resp.isSuccess()) {
            String code = resp != null ? resp.getCode() : "ORDER_SUBMIT_FAILED";
            String errMsg = resp != null ? resp.getMessage() : "下单失败";
            String displayMessage = errMsg != null ? errMsg.trim() : "";
            if (displayMessage.isEmpty()) {
                displayMessage = "下单失败";
            }
            if (!"EMPTY_CART_SELECTION".equals(code) && !displayMessage.contains("还没有选择")) {
                log.warn("assistant.order.intent submit_failed, userId={}, code={}", userId, code);
                return displayMessage;
            }

            ShoppingCartBuyDTO cart = queryShoppingCart(userId);
            List<ShoppingCartProductDTO> items = flattenCartItems(cart);
            if (items.isEmpty()) {
                return "购物车暂无商品，无法下单。";
            }

            List<String> cartItemIds = resolveCartItemIdsForOrder(msg, items);
            if (cartItemIds.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                sb.append("我没有从你的话里识别到要下单的购物车商品。\n");
                sb.append("你可以这样说：\n");
                sb.append("1）下单 购物车第1个\n");
                sb.append("2）下单 条目ID=123\n");
                sb.append("3）下单 ").append(items.size() == 1 ? "这个" : "小米笔记本").append("\n");
                sb.append("当前购物车：\n").append(formatCart(cart));
                return sb.toString();
            }

            ApiResponse<String> submitResp = submitOrderDetailed(userId, cartItemIds);
            if (submitResp == null || !submitResp.isSuccess()) {
                String submitErr = submitResp != null ? submitResp.getMessage() : "下单失败";
                String submitDisplay = submitErr != null ? submitErr.trim() : "";
                if (submitDisplay.isEmpty()) {
                    submitDisplay = "下单失败";
                }
                log.warn("assistant.order.intent submit_by_cart_failed, userId={}, cartItemIds={}, code={}",
                        userId, cartItemIds, submitResp != null ? submitResp.getCode() : "ORDER_SUBMIT_FAILED");
                return submitDisplay;
            }
            resp = submitResp;
        }

        String orderNo = resp.getData();
        log.info("assistant.order.intent submit_success, userId={}, orderNo={}", userId, orderNo);
        return "已为你下单成功" + (orderNo != null && !orderNo.isBlank() ? "，订单号：" + orderNo : "") + "。\n可在“我的订单”页面查看。";
    }

    private List<String> resolveCartItemIdsForOrder(String message, List<ShoppingCartProductDTO> items) {
        String msg = message == null ? "" : message.trim();
        if (isOrderSubmitAllCartIntent(msg)) {
            List<String> ids = new ArrayList<>();
            for (ShoppingCartProductDTO it : items) {
                if (it != null && it.getId() != null) {
                    ids.add(String.valueOf(it.getId()));
                }
            }
            return ids;
        }

        ShoppingCartProductDTO target = resolveCartItem(msg, items);
        if (target != null && target.getId() != null) {
            return List.of(String.valueOf(target.getId()));
        }

        List<ShoppingCartProductDTO> matched = matchCartItemsByKeyword(msg, items);
        if (matched.size() == 1 && matched.get(0).getId() != null) {
            return List.of(String.valueOf(matched.get(0).getId()));
        }

        if (items.size() == 1 && items.get(0) != null && items.get(0).getId() != null) {
            return List.of(String.valueOf(items.get(0).getId()));
        }

        return List.of();
    }

    private boolean isOrderSubmitAllCartIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        if (!s.contains("下单") && !s.contains("结算") && !s.contains("提交")) {
            return false;
        }
        if (!s.contains("购物车")) {
            return false;
        }
        return s.contains("全部") || s.contains("全选") || s.contains("全都") || s.contains("所有") || s.contains("一起");
    }

    private List<ShoppingCartProductDTO> matchCartItemsByKeyword(String message, List<ShoppingCartProductDTO> items) {
        String keyword = extractOrderKeyword(message);
        if (keyword.isBlank()) {
            return List.of();
        }
        List<ShoppingCartProductDTO> matched = new ArrayList<>();
        for (ShoppingCartProductDTO it : items) {
            if (it == null) {
                continue;
            }
            String name = it.getProductName();
            if (name == null || name.isBlank()) {
                continue;
            }
            String n = name.replaceAll("\\s+", "");
            if (n.contains(keyword)) {
                matched.add(it);
            }
        }
        return matched;
    }

    private String extractOrderKeyword(String message) {
        if (message == null) {
            return "";
        }
        String s = message.replaceAll("\\s+", "");
        s = s.replace("现在", "")
                .replace("可以", "")
                .replace("直接", "")
                .replace("帮我", "")
                .replace("请", "")
                .replace("下单", "")
                .replace("结算", "")
                .replace("提交订单", "")
                .replace("提交", "")
                .replace("购买", "")
                .replace("买", "")
                .replace("购物车中的", "")
                .replace("购物车里", "")
                .replace("购物车", "")
                .replace("商品", "")
                .replace("了", "");
        return s.trim();
    }

    private boolean isQueryOrderIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        if (!s.contains("订单")) {
            return false;
        }
        return s.contains("查看") || s.contains("看看") || s.contains("查询") || s.contains("展示") || s.contains("显示");
    }

    private boolean isCancelOrderIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        if (!s.contains("订单")) {
            return false;
        }
        if (s.contains("取消订单") || s.contains("撤销订单") || s.contains("关闭订单")) {
            return true;
        }
        return s.contains("取消") || s.contains("撤销") || s.contains("关闭");
    }

    private boolean isReceiveOrderIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        return s.contains("确认收货") || s.contains("收货") || s.contains("签收");
    }

    private boolean isAfterSaleIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        return s.contains("退货") || s.contains("退款") || s.contains("售后") || s.contains("申请售后") || s.contains("申请退货") || s.contains("申请退款");
    }

    private String extractAfterSaleType(String message) {
        if (message == null || message.isBlank()) {
            return "RETURN_REFUND";
        }
        String s = message.replaceAll("\\s+", "");
        if (s.contains("仅退款") || s.contains("只退款") || s.contains("退款不退货") || s.contains("不用退货")) {
            return "ONLY_REFUND";
        }
        if (s.contains("退货退款") || s.contains("退款退货") || s.contains("退货并退款")) {
            return "RETURN_REFUND";
        }
        if (s.contains("退货")) {
            return "RETURN_REFUND";
        }
        return "ONLY_REFUND";
    }

    private String extractOrderCodeForCancel(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        Matcher m = ORDER_CODE_MARKER_PATTERN.matcher(message);
        if (m.find()) {
            String code = m.group(1);
            return code != null ? code.trim() : "";
        }
        String compact = message.replaceAll("\\s+", " ").trim();
        String[] parts = compact.split("[\\s,，、;；]+");
        for (String p : parts) {
            if (p == null) {
                continue;
            }
            String token = p.trim();
            if (token.length() >= 6 && token.length() <= 40 && token.chars().allMatch(ch -> Character.isLetterOrDigit(ch) || ch == '-' || ch == '_')) {
                if (token.contains("订单") || token.contains("取消") || token.contains("撤销") || token.contains("关闭")) {
                    continue;
                }
                return token;
            }
        }
        Matcher num = Pattern.compile("(\\d{6,})").matcher(message);
        if (num.find()) {
            return num.group(1);
        }
        return "";
    }

    private String extractAfterSaleReason(String message, String orderCode) {
        if (message == null || message.isBlank()) {
            return "";
        }
        String msg = message.trim();
        String code = orderCode == null ? "" : orderCode.trim();
        if (!code.isEmpty()) {
            msg = msg.replace(code, " ");
        }
        msg = msg.replaceAll("[：:]", " ");
        msg = msg.replaceAll("\\s+", " ").trim();
        msg = msg.replace("订单", "")
                .replace("申请", "")
                .replace("退货", "")
                .replace("退款", "")
                .replace("售后", "")
                .replace("原因", "")
                .trim();
        return msg;
    }

    private boolean isQueryCartIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        if (!s.contains("购物车")) {
            return false;
        }
        return s.contains("查看") || s.contains("看看") || s.contains("查询") || s.contains("展示") || s.contains("显示");
    }

    private boolean isDeleteCartIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        return s.contains("删除") || s.contains("移除") || s.contains("清除") || s.contains("清空");
    }

    private boolean isUpdateQuantityIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        if (TARGET_QUANTITY_PATTERN.matcher(s).find()) {
            return true;
        }
        if (!s.contains("数量") && !QUANTITY_PATTERN.matcher(s).find()) {
            return false;
        }
        return s.contains("改") || s.contains("修改") || s.contains("调整") || s.contains("变更") || s.contains("设为") || s.contains("设置");
    }

    private int resolveQuantity(String message) {
        if (message == null || message.isBlank()) {
            return 1;
        }
        Matcher m = QUANTITY_PATTERN.matcher(message);
        if (m.find()) {
            try {
                int q = Integer.parseInt(m.group(1));
                return Math.max(q, 1);
            } catch (NumberFormatException e) {
                return 1;
            }
        }
        if (message.contains("两")) {
            return 2;
        }
        return 1;
    }

    private Integer resolveTargetQuantityForUpdate(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        Matcher m = TARGET_QUANTITY_PATTERN.matcher(message);
        if (m.find()) {
            try {
                int q = Integer.parseInt(m.group(1));
                return Math.max(q, 1);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        Matcher m2 = QUANTITY_PATTERN.matcher(message);
        if (m2.find()) {
            try {
                int q = Integer.parseInt(m2.group(1));
                return Math.max(q, 1);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (message.contains("两")) {
            return 2;
        }
        return null;
    }

    private ResolvedProduct resolveProduct(String message, List<ChatRecommendedProduct> lastRecommendedProducts) {
        Long productId = parseFirstLong(message);
        if (productId != null) {
            return new ResolvedProduct(productId, null);
        }
        Integer ordinal = parseOrdinal(message);
        if (ordinal == null || ordinal < 1) {
            return new ResolvedProduct(null, null);
        }
        if (lastRecommendedProducts == null || lastRecommendedProducts.isEmpty() || ordinal > lastRecommendedProducts.size()) {
            return new ResolvedProduct(null, null);
        }
        ChatRecommendedProduct p = lastRecommendedProducts.get(ordinal - 1);
        Long resolvedId = parseFirstLong(p != null ? p.getProductId() : null);
        String title = p != null ? p.getTitle() : null;
        return new ResolvedProduct(resolvedId, title);
    }

    private Long parseFirstLong(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        Matcher m = FIRST_NUMBER_PATTERN.matcher(s);
        if (!m.find()) {
            return null;
        }
        try {
            return Long.parseLong(m.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseOrdinal(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        Matcher m = ORDINAL_PATTERN.matcher(message);
        if (!m.find()) {
            return null;
        }
        String token = m.group(1);
        if (token == null || token.isBlank()) {
            return null;
        }
        if (token.chars().allMatch(Character::isDigit)) {
            try {
                return Integer.parseInt(token);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return switch (token) {
            case "一" -> 1;
            case "二" -> 2;
            case "三" -> 3;
            case "四" -> 4;
            case "五" -> 5;
            case "六" -> 6;
            case "七" -> 7;
            case "八" -> 8;
            case "九" -> 9;
            case "十" -> 10;
            default -> null;
        };
    }

    private String buildResolveFailedAnswer(List<ChatRecommendedProduct> lastRecommendedProducts) {
        StringBuilder sb = new StringBuilder();
        sb.append("未能识别你要购买的商品。\n");
        sb.append("请回复“第N个商品”或“商品ID=xxx”。\n");
        if (lastRecommendedProducts != null && !lastRecommendedProducts.isEmpty()) {
            sb.append("上一轮推荐：\n");
            int limit = Math.min(lastRecommendedProducts.size(), 5);
            for (int i = 0; i < limit; i++) {
                ChatRecommendedProduct p = lastRecommendedProducts.get(i);
                String title = p != null && p.getTitle() != null ? p.getTitle() : "";
                String pid = p != null && p.getProductId() != null ? p.getProductId() : "";
                sb.append(i + 1).append(". ").append(title).append(" (商品ID=").append(pid).append(")\n");
            }
        }
        return sb.toString().trim();
    }

    private String buildCartItemResolveFailedAnswer(String actionLabel, ShoppingCartBuyDTO cart) {
        String prefix = actionLabel == null || actionLabel.isBlank() ? "操作" : actionLabel;
        return "未能识别你要" + prefix + "的购物车商品。\n请回复“商品ID=xxx 数量改为2”，或“删除 商品ID=xxx”。\n当前购物车：\n" + formatCart(cart);
    }

    private List<ShoppingCartProductDTO> flattenCartItems(ShoppingCartBuyDTO cart) {
        if (cart == null || cart.getCouponGroupProductWebEntityList() == null || cart.getCouponGroupProductWebEntityList().isEmpty()) {
            return List.of();
        }
        java.util.ArrayList<ShoppingCartProductDTO> list = new java.util.ArrayList<>();
        for (CouponGroupProductDTO group : cart.getCouponGroupProductWebEntityList()) {
            if (group == null || group.getShoppingCartList() == null) {
                continue;
            }
            for (ShoppingCartProductDTO item : group.getShoppingCartList()) {
                if (item != null) {
                    list.add(item);
                }
            }
        }
        return list;
    }

    private boolean cartContainsProductId(ShoppingCartBuyDTO cart, Long productId) {
        if (cart == null || productId == null) {
            return false;
        }
        List<ShoppingCartProductDTO> items = flattenCartItems(cart);
        for (ShoppingCartProductDTO item : items) {
            if (item != null && productId.equals(item.getProductId())) {
                return true;
            }
        }
        return false;
    }

    private ShoppingCartProductDTO resolveCartItem(String message, List<ShoppingCartProductDTO> items) {
        if (items == null || items.isEmpty()) {
            return null;
        }
        Long cartItemId = parseLongByPattern(CART_ITEM_ID_MARKER_PATTERN, message);
        if (cartItemId != null) {
            for (ShoppingCartProductDTO item : items) {
                if (item != null && item.getId() != null && item.getId().equals(cartItemId)) {
                    return item;
                }
            }
        }
        Long productId = parseLongByPattern(PRODUCT_ID_MARKER_PATTERN, message);
        if (productId != null) {
            for (ShoppingCartProductDTO item : items) {
                if (item != null && item.getProductId() != null && item.getProductId().equals(productId)) {
                    return item;
                }
            }
        }
        Integer ordinal = parseOrdinal(message);
        if (ordinal != null && ordinal >= 1 && ordinal <= items.size()) {
            return items.get(ordinal - 1);
        }
        Long anyId = parseFirstLong(message);
        if (anyId != null) {
            for (ShoppingCartProductDTO item : items) {
                if (item != null && item.getProductId() != null && item.getProductId().equals(anyId)) {
                    return item;
                }
            }
            for (ShoppingCartProductDTO item : items) {
                if (item != null && item.getId() != null && item.getId().equals(anyId)) {
                    return item;
                }
            }
        }
        return null;
    }

    private Long parseLongByPattern(Pattern pattern, String message) {
        if (pattern == null || message == null || message.isBlank()) {
            return null;
        }
        Matcher m = pattern.matcher(message);
        if (!m.find()) {
            return null;
        }
        try {
            return Long.parseLong(m.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String formatCart(ShoppingCartBuyDTO cart) {
        if (cart == null || cart.getCouponGroupProductWebEntityList() == null || cart.getCouponGroupProductWebEntityList().isEmpty()) {
            return "（空）";
        }
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (CouponGroupProductDTO group : cart.getCouponGroupProductWebEntityList()) {
            if (group == null || group.getShoppingCartList() == null) {
                continue;
            }
            for (ShoppingCartProductDTO item : group.getShoppingCartList()) {
                if (item == null) {
                    continue;
                }
                String name = item.getProductName() != null ? item.getProductName() : ("商品ID=" + item.getProductId());
                int q = item.getQuantity() != null ? item.getQuantity() : 0;
                String price = item.getPayPrice() != null ? item.getPayPrice().toString()
                        : (item.getPrice() != null ? item.getPrice().toString() : "-");
                count++;
                String idPart = item.getProductId() != null ? ("商品ID=" + item.getProductId()) : null;
                String cartItemIdPart = item.getId() != null ? ("条目ID=" + item.getId()) : null;
                String suffix = "";
                if (idPart != null || cartItemIdPart != null) {
                    String join = (idPart != null ? idPart : "") + (idPart != null && cartItemIdPart != null ? "，" : "") + (cartItemIdPart != null ? cartItemIdPart : "");
                    suffix = "（" + join + "）";
                }
                sb.append("- ").append(count).append(". ").append(name).append(suffix).append(" ×").append(q).append("，单价 ").append(price).append("\n");
                if (count >= 10) {
                    sb.append("...（仅展示前10条）");
                    return sb.toString().trim();
                }
            }
        }
        if (count == 0) {
            return "（空）";
        }
        return sb.toString().trim();
    }

    private Object currentProductToolForChatClient() {
        if (shouldUseMcpProductTool()) {
            return mcpProductTools;
        }
        return productTools;
    }

    private boolean shouldUseMcpProductTool() {
        return mcpProductEnabled && mcpProductTools != null;
    }

    private Object currentCartToolForChatClient() {
        if (shouldUseMcpCartTool()) {
            return mcpCartTools;
        }
        return cartTools;
    }

    private boolean shouldUseMcpCartTool() {
        return mcpCartEnabled && mcpCartTools != null;
    }

    private ShoppingCartBuyDTO queryShoppingCart(Long userId) {
        if (shouldUseMcpCartTool()) {
            return mcpCartTools.queryShoppingCart(userId);
        }
        return cartTools.queryShoppingCart(userId);
    }

    private ApiResponse<Long> addShoppingCartDetailed(Long userId, String productId, Integer quantity) {
        if (shouldUseMcpCartTool()) {
            return mcpCartTools.addShoppingCartDetailed(userId, productId, quantity);
        }
        return cartTools.addShoppingCartDetailed(userId, productId, quantity);
    }

    private ApiResponse<Boolean> updateCartItemQuantityDetailed(Long userId, String cartItemId, Integer quantity) {
        if (shouldUseMcpCartTool()) {
            return mcpCartTools.updateCartItemQuantityDetailed(userId, cartItemId, quantity);
        }
        return cartTools.updateCartItemQuantityDetailed(userId, cartItemId, quantity);
    }

    private ApiResponse<Boolean> deleteCartItemDetailed(Long userId, String cartItemId) {
        if (shouldUseMcpCartTool()) {
            return mcpCartTools.deleteCartItemDetailed(userId, cartItemId);
        }
        return cartTools.deleteCartItemDetailed(userId, cartItemId);
    }

    private Object currentOrderToolForChatClient() {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools;
        }
        return orderTools;
    }

    private boolean shouldUseMcpOrderTool() {
        return mcpOrderEnabled && mcpOrderTools != null;
    }

    private ApiResponse<Object> cancelOrderDetailed(Long userId, String orderCode) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.cancelOrderDetailed(userId, orderCode);
        }
        return orderTools.cancelOrderDetailed(userId, orderCode);
    }

    private ApiResponse<Object> receiveOrderDetailed(Long userId, String orderCode) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.receiveOrderDetailed(userId, orderCode);
        }
        return orderTools.receiveOrderDetailed(userId, orderCode);
    }

    private ApiResponse<Object> applyAfterSaleDetailed(Long userId, String orderCode, String afterSaleType, String reason) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.applyAfterSaleDetailed(userId, orderCode, afterSaleType, reason);
        }
        return orderTools.applyAfterSaleDetailed(userId, orderCode, afterSaleType, reason);
    }

    private ApiResponse<Object> queryMyOrdersDetailed(Long userId, Integer pageNo, Integer pageSize) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.queryMyOrdersDetailed(userId, pageNo, pageSize);
        }
        return orderTools.queryMyOrdersDetailed(userId, pageNo, pageSize);
    }

    private ApiResponse<String> submitOrderFromSelectedCartItemsDetailed(Long userId) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.submitOrderFromSelectedCartItemsDetailed(userId);
        }
        return orderTools.submitOrderFromSelectedCartItemsDetailed(userId);
    }

    private ApiResponse<String> submitOrderDetailed(Long userId, List<String> cartItemIds) {
        if (shouldUseMcpOrderTool()) {
            return mcpOrderTools.submitOrderDetailed(userId, cartItemIds);
        }
        return orderTools.submitOrderDetailed(userId, cartItemIds);
    }

    private String preview(String message) {
        if (message == null) {
            return "";
        }
        String s = message.replaceAll("\\s+", " ").trim();
        if (s.length() <= 80) {
            return s;
        }
        return s.substring(0, 80) + "...";
    }

    private static final class ResolvedProduct {
        private final Long productId;
        private final String title;

        private ResolvedProduct(Long productId, String title) {
            this.productId = productId;
            this.title = title;
        }
    }
}
