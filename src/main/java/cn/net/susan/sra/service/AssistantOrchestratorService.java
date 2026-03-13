package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.BusinessException;
import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.domain.SendMessageResponse;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;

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

    public AssistantOrchestratorService(ShoppingAssistantService shoppingAssistantService,
                                        RecommendationService recommendationService,
                                        ChatSessionService chatSessionService,
                                        RateLimiterService rateLimiterService,
                                        CartService cartService) {
        this.shoppingAssistantService = shoppingAssistantService;
        this.recommendationService = recommendationService;
        this.chatSessionService = chatSessionService;
        this.rateLimiterService = rateLimiterService;
        this.cartService = cartService;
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
     * @param message   用户消息
     * @return 带有回答、推荐与购物车信息的响应
     */
    public SendMessageResponse chat(String sessionId, String message) {
        long startNs = System.nanoTime();
        var sessionOpt = chatSessionService.findSession(sessionId);
        if (sessionOpt.isEmpty()) {
            log.warn("assistant.chat session_not_found, sessionId={}, costMs={}",
                    sessionId, (System.nanoTime() - startNs) / 1_000_000);
            throw new BusinessException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "会话不存在或已过期");
        }
        boolean allowed = rateLimiterService.allow("session:" + sessionId);
        if (!allowed) {
            log.warn("assistant.chat rate_limited, sessionId={}, costMs={}",
                    sessionId, (System.nanoTime() - startNs) / 1_000_000);
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "请求过于频繁，请稍后再试");
        }

        chatSessionService.increaseCount(sessionId);
        var session = sessionOpt.get();
        var resp = new SendMessageResponse(null, DEFAULT_SUGGESTIONS);

        if (isCartIntent(message)) {
            String answer = shoppingAssistantService.handleCartAction(
                    DEMO_USER_ID,
                    message,
                    session.getLastRecommendedProducts()
            );
            resp.setAnswer(answer);
            resp.setCart(cartService.queryCart(DEMO_USER_ID));
            log.info("assistant.chat cart_intent done, sessionId={}, costMs={}",
                    sessionId, (System.nanoTime() - startNs) / 1_000_000);
            return resp;
        }

        ChatRequest chatRequest = new ChatRequest();
        chatRequest.setMessage(message);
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
        log.info("assistant.chat success, sessionId={}, hasProducts={}, costMs={}",
                sessionId, resp.getProducts() != null && !resp.getProducts().isEmpty(),
                (System.nanoTime() - startNs) / 1_000_000);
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
}
