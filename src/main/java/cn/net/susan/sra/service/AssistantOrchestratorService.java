package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.domain.SendMessageResponse;
import cn.net.susan.sra.util.AssertUtil;
import cn.net.susan.sra.workflow.ConversationWorkflowService;
import cn.net.susan.sra.workflow.WorkflowChatResult;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;

/**
 * 智能助手编排 服务层
 *
 * 负责会话校验、限流、意图识别（购物车/订单）与智能回答、商品推荐结果的统一编排与聚合输出。
 *
 * @author 苏三 该项目是知识星球：java突击队 的内部项目
 * @date 2026-03-24
 */
@Slf4j
public class AssistantOrchestratorService {

    /**
     * 智能助手编排服务
     * 负责会话校验、限流、智能对话、商品推荐与购物车意图处理的统一编排
     */
    private final ShoppingAssistantService shoppingAssistantService;
    private final RecommendationService recommendationService;
    private final ChatSessionService chatSessionService;
    private final RateLimiterService rateLimiterService;
    private final CartService cartService;
    private final MemoryService memoryService;
    private final ConversationWorkflowService conversationWorkflowService;

    public AssistantOrchestratorService(ShoppingAssistantService shoppingAssistantService,
                                        RecommendationService recommendationService,
                                        ChatSessionService chatSessionService,
                                        RateLimiterService rateLimiterService,
                                        CartService cartService,
                                        MemoryService memoryService,
                                        ConversationWorkflowService conversationWorkflowService) {
        this.shoppingAssistantService = shoppingAssistantService;
        this.recommendationService = recommendationService;
        this.chatSessionService = chatSessionService;
        this.rateLimiterService = rateLimiterService;
        this.cartService = cartService;
        this.memoryService = memoryService;
        this.conversationWorkflowService = conversationWorkflowService;
    }

    private static final List<String> DEFAULT_SUGGESTIONS = List.of(
            "性价比高的降噪耳机",
            "适合新手的机械键盘",
            "300元以内的护肤礼盒"
    );

    private static final Long DEMO_USER_ID = 1L;
    private static final Pattern CART_QUERY_INTENT = Pattern.compile(".*(查看|看看|查询|展示|显示).*(购物车).*|.*(购物车).*(查看|看看|查询|展示|显示).*");
    private static final Pattern CART_ADD_INTENT = Pattern.compile(".*(买|购买|下单|加入|添加|放入|加到).*(第|商品|购物车).*|.*(第\\s*\\d+|第一个|第二个|第三个|第\\s*[0-9一二三四五六七八九十]+个).*");
    private static final Pattern CART_UPDATE_INTENT = Pattern.compile(".*(改|修改|调整|变更|设为|设置).*(数量|件|个|份).*|.*(数量).*(改|修改|调整|变更|设为|设置).*");
    private static final Pattern CART_DELETE_INTENT = Pattern.compile(".*(删除|移除|去掉|清除|清空).*(购物车|商品|第|条目|ID|id).*|.*(购物车).*(清空).*");
    private static final Pattern ORDER_QUERY_INTENT = Pattern.compile(".*(查看|看看|查询|展示|显示).*(订单).*|.*(订单).*(查看|看看|查询|展示|显示).*");
    private static final Pattern ORDER_SUBMIT_INTENT = Pattern.compile(".*(下单|提交订单|结算).*(购物车|已选|选中|勾选).*|.*(购物车|已选|选中|勾选).*(下单|提交订单|结算).*");
    private static final Pattern ORDER_CANCEL_INTENT = Pattern.compile(".*(取消|撤销|关闭).*(订单).*|.*(订单).*(取消|撤销|关闭).*");
    private static final Pattern ORDER_RECEIVE_INTENT = Pattern.compile(".*(确认收货|收货|签收).*");
    private static final Pattern ORDER_AFTER_SALE_INTENT = Pattern.compile(".*(退货|退款|售后|申请售后|申请退货|申请退款).*");
    private static final Pattern BUDGET_RANGE_PATTERN = Pattern.compile("([0-9]{2,6})\\s*(?:元|块|rmb)?\\s*(?:-|到|~|～|—|至)\\s*([0-9]{2,6})\\s*(?:元|块|rmb)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_MAX_PATTERN = Pattern.compile("([0-9]{2,6})\\s*(?:元|块|rmb)?\\s*(?:以内|以下|不超过|最多|上限)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_PREFIX_PATTERN = Pattern.compile("(?:预算|价位|价格)\\s*[:：]?\\s*([0-9]{2,6})\\s*(?:元|块|rmb)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_WAN_MAX_PATTERN = Pattern.compile("([0-9]{1,3})\\s*万\\s*(?:以内|以下|不超过|最多|上限|左右)?");

    /**
     * 新建会话
     *
     * @return 新建的会话
     */
    public ChatSession createSession() {
        return chatSessionService.createSession();
    }

    /**
     * 处理用户聊天请求
     * 包括会话校验、限流、购物车意图识别与处理、智能回答与推荐结果整合
     *
     * @param sessionId 会话ID
     * @param userId    用户ID（可为空；为空时使用演示用户）
     * @param message   用户消息
     * @return 带有回答、推荐与购物车信息的响应
     */
    public SendMessageResponse chat(String sessionId, String userId, String message) {
        var sessionOpt = chatSessionService.findSession(sessionId);
        if (sessionOpt.isEmpty()) {
            if (memoryService != null && memoryService.hasHistory(sessionId)) {
                chatSessionService.createSessionWithId(sessionId);
                sessionOpt = chatSessionService.findSession(sessionId);
            } else {
                log.warn("assistant.chat session_not_found, sessionId={}", sessionId);
                AssertUtil.fail(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "会话不存在或已过期");
            }
        }
        boolean allowed = rateLimiterService.allow("session:" + sessionId);
        // 统一在断言点抛出业务异常，由全局异常处理器统一包装返回
        AssertUtil.isTrue(allowed, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "请求过于频繁，请稍后再试");

        chatSessionService.increaseCount(sessionId);
        var session = sessionOpt.get();
        var resp = new SendMessageResponse(null, DEFAULT_SUGGESTIONS);
        Long effectiveUserId = resolveUserId(userId).orElse(DEMO_USER_ID);
        BudgetRange budget = parseBudgetPreference(message);
        if (budget != null) {
            chatSessionService.updateBudgetPreference(sessionId, budget.minYuan, budget.maxYuan);
        }

        // 流程型对话优先：命中工作流则直接返回，未命中则继续走原有意图识别/聊天/推荐链路
        Optional<WorkflowChatResult> workflowResp = conversationWorkflowService != null
                ? conversationWorkflowService.tryHandle(sessionId, effectiveUserId, message)
                : Optional.empty();
        if (workflowResp.isPresent()) {
            WorkflowChatResult r = workflowResp.get();
            resp.setAnswer(r.getAnswer());
            if (r.isIncludeCart()) {
                resp.setCart(cartService.queryCart(effectiveUserId));
            }
            if (memoryService != null) {
                memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
            }
            log.info("assistant.chat workflow handled, sessionId={}", sessionId);
            return resp;
        }

        if (isOrderIntent(message)) {
            if (isOrderConfirmIntent(message)) {
                String answer = shoppingAssistantService.handleOrderAction(effectiveUserId, message);
                resp.setAnswer(answer);
                resp.setCart(cartService.queryCart(effectiveUserId));
                if (memoryService != null) {
                    memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
                }
                log.info("assistant.chat order_confirm_intent done, sessionId={}", sessionId);
                return resp;
            }
            String answer = shoppingAssistantService.handleOrderAction(effectiveUserId, message);
            resp.setAnswer(answer);
            resp.setCart(cartService.queryCart(effectiveUserId));
            if (memoryService != null) {
                memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
            }
            log.info("assistant.chat order_intent done, sessionId={}", sessionId);
            return resp;
        }

        if (isCartIntent(message)) {
            String answer = shoppingAssistantService.handleCartAction(
                    effectiveUserId,
                    message,
                    session.getLastRecommendedProducts()
            );
            resp.setAnswer(answer);
            resp.setCart(cartService.queryCart(effectiveUserId));
            if (memoryService != null) {
                memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
            }
            log.info("assistant.chat cart_intent done, sessionId={}", sessionId);
            return resp;
        }

        ChatRequest chatRequest = new ChatRequest();
        chatRequest.setMessage(message);
        chatRequest.setUserId(String.valueOf(effectiveUserId));
        chatRequest.setSessionId(sessionId);
        chatRequest.setScene("chat");
        String answer = shoppingAssistantService.chat(chatRequest);
        resp.setAnswer(answer);
        RecommendationRequest recReq = new RecommendationRequest();
        recReq.setScene("CHAT");
        recReq.setQuery(message);
        RecommendationResponse recResp = recommendationService.recommend(recReq);
        if (recResp != null && recResp.getItems() != null && !recResp.getItems().isEmpty()) {
            resp.setProducts(recResp.getItems());
            resp.setAnswer(buildChatAnswerFromProducts(recResp.getItems()));
            chatSessionService.updateLastRecommendedProducts(sessionId, recResp.getItems().stream()
                    .map(item -> {
                        ChatRecommendedProduct p = new ChatRecommendedProduct();
                        p.setProductId(item.getProductId());
                        p.setTitle(item.getTitle());
                        return p;
                    })
                    .collect(Collectors.toList()));
            log.info("assistant.chat recommended, sessionId={}, items={}", sessionId, recResp.getItems().size());
        }
        if (memoryService != null) {
            memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
        }
        log.info("assistant.chat success, sessionId={}, hasProducts={}",
                sessionId, resp.getProducts() != null && !resp.getProducts().isEmpty());
        return resp;
    }

    private boolean isCartIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.trim();
        return CART_QUERY_INTENT.matcher(s).matches()
                || CART_ADD_INTENT.matcher(s).matches()
                || CART_UPDATE_INTENT.matcher(s).matches()
                || CART_DELETE_INTENT.matcher(s).matches();
    }

    private boolean isOrderIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.trim();
        return ORDER_QUERY_INTENT.matcher(s).matches()
                || ORDER_SUBMIT_INTENT.matcher(s).matches()
                || ORDER_CANCEL_INTENT.matcher(s).matches()
                || ORDER_RECEIVE_INTENT.matcher(s).matches()
                || ORDER_AFTER_SALE_INTENT.matcher(s).matches();
    }

    private boolean isOrderConfirmIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        if (!s.contains("确认") && !s.contains("确定") && !s.contains("是的") && !s.equalsIgnoreCase("ok")) {
            return false;
        }
        return s.contains("下单") || s.contains("订单") || s.contains("结算");
    }

    private java.util.Optional<Long> resolveUserId(String rawUserId) {
        if (rawUserId == null || rawUserId.isBlank()) {
            return java.util.Optional.empty();
        }
        String s = rawUserId.trim();
        if (!s.matches("\\d+")) {
            return java.util.Optional.empty();
        }
        try {
            long v = Long.parseLong(s);
            return v > 0 ? java.util.Optional.of(v) : java.util.Optional.empty();
        } catch (NumberFormatException e) {
            return java.util.Optional.empty();
        }
    }

    /**
     * 根据结构化推荐生成面向用户的可读答案
     *
     * @param items 推荐项
     * @return 展示文案
     */
    private String buildChatAnswerFromProducts(List<ProductRecommendationItem> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("我为你推荐以下几款：\n");
        final String INDENT = "\u00A0\u00A0\u00A0";
        for (int i = 0; i < items.size(); i++) {
            ProductRecommendationItem item = items.get(i);
            String title = item != null && item.getTitle() != null ? item.getTitle().trim() : "";
            if (title.isEmpty()) {
                title = "推荐商品";
            }
            String brand = item != null && item.getBrand() != null ? item.getBrand().trim() : "";
            String spec = item != null && item.getSpec() != null ? item.getSpec().trim() : "";
            String reason = item != null && item.getReason() != null ? item.getReason().trim() : "";
            sb.append(INDENT).append(" **").append(title).append("**");
            if (!brand.isEmpty()) {
                sb.append(INDENT).append("品牌：").append(brand);
            }
            sb.append(INDENT).append("规格：").append(spec.isEmpty() ? "未提供具体配置" : spec);
            if (!reason.isEmpty()) {
                sb.append(INDENT).append("推荐理由：").append(reason);
            }
            if (i < items.size() - 1) {
                sb.append("\n");
            }
        }
        sb.append("\n\n如果你告诉我你的预算上限、常用场景（办公/编程/游戏）和偏好（轻薄/续航/屏幕），我可以再精确筛选。");
        return sb.toString();
    }

    private BudgetRange parseBudgetPreference(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String s = message.replaceAll("\\s+", "");
        java.util.regex.Matcher range = BUDGET_RANGE_PATTERN.matcher(s);
        if (range.find()) {
            Integer a = parsePositiveInt(range.group(1));
            Integer b = parsePositiveInt(range.group(2));
            if (a == null && b == null) {
                return null;
            }
            if (a != null && b != null) {
                return a <= b ? new BudgetRange(a, b) : new BudgetRange(b, a);
            }
            return new BudgetRange(a, b);
        }
        java.util.regex.Matcher max = BUDGET_MAX_PATTERN.matcher(s);
        if (max.find()) {
            Integer v = parsePositiveInt(max.group(1));
            return v != null ? new BudgetRange(null, v) : null;
        }
        java.util.regex.Matcher prefix = BUDGET_PREFIX_PATTERN.matcher(s);
        if (prefix.find()) {
            Integer v = parsePositiveInt(prefix.group(1));
            return v != null ? new BudgetRange(null, v) : null;
        }
        java.util.regex.Matcher wan = BUDGET_WAN_MAX_PATTERN.matcher(s);
        if (wan.find()) {
            Integer v = parsePositiveInt(wan.group(1));
            if (v == null) {
                return null;
            }
            return new BudgetRange(null, v * 10000);
        }
        return null;
    }

    private Integer parsePositiveInt(String s) {
        if (s == null) {
            return null;
        }
        String v = s.trim();
        if (!v.matches("\\d+")) {
            return null;
        }
        try {
            int n = Integer.parseInt(v);
            return n > 0 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static final class BudgetRange {
        private final Integer minYuan;
        private final Integer maxYuan;

        private BudgetRange(Integer minYuan, Integer maxYuan) {
            this.minYuan = minYuan;
            this.maxYuan = maxYuan;
        }
    }
}
