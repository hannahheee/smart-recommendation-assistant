package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.SendMessageRequest;
import cn.net.susan.sra.domain.SendMessageResponse;
import cn.net.susan.sra.service.ChatSessionService;
import cn.net.susan.sra.service.RecommendationService;
import cn.net.susan.sra.service.RateLimiterService;
import cn.net.susan.sra.service.ShoppingAssistantService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 智能助手API控制器
 * 提供用户对话和商品推荐的REST接口
 */
@RestController
@RequestMapping("/api")
public class AssistantController {

    private final ShoppingAssistantService shoppingAssistantService;
    private final RecommendationService recommendationService;
    private final ChatSessionService chatSessionService;
    private final RateLimiterService rateLimiterService;

    private static final List<String> DEFAULT_SUGGESTIONS = List.of(
            "性价比高的降噪耳机",
            "适合新手的机械键盘",
            "300元以内的护肤礼盒"
    );

    public AssistantController(ShoppingAssistantService shoppingAssistantService,
                               RecommendationService recommendationService,
                               ChatSessionService chatSessionService,
                               RateLimiterService rateLimiterService) {
        this.shoppingAssistantService = shoppingAssistantService;
        this.recommendationService = recommendationService;
        this.chatSessionService = chatSessionService;
        this.rateLimiterService = rateLimiterService;
    }

    @PostMapping("/assistant/sessions")
    public ResponseEntity<ApiResponse<ChatSession>> createSession() {
        ChatSession session = chatSessionService.createSession();
        return ResponseEntity.ok(ApiResponse.ok(session));
    }

    @PostMapping("/assistant/chat")
    public ResponseEntity<ApiResponse<SendMessageResponse>> chat(@Valid @RequestBody SendMessageRequest request) {
        String sessionId = request.getSessionId();
        var sessionOpt = chatSessionService.findSession(sessionId);
        if (sessionOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.fail("SESSION_NOT_FOUND", "会话不存在或已过期"));
        }
        boolean allowed = rateLimiterService.allow("session:" + sessionId);
        if (!allowed) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(ApiResponse.fail("RATE_LIMITED", "请求过于频繁，请稍后再试"));
        }

        chatSessionService.increaseCount(sessionId);
        ChatRequest chatRequest = new ChatRequest();
        chatRequest.setMessage(request.getMessage());
        String answer = shoppingAssistantService.chat(chatRequest);
        SendMessageResponse resp = new SendMessageResponse(answer, DEFAULT_SUGGESTIONS);
        RecommendationRequest recReq = new RecommendationRequest();
        recReq.setScene("CHAT");
        recReq.setQuery(request.getMessage());
        RecommendationResponse recResp = recommendationService.recommend(recReq);
        if (recResp != null && recResp.getItems() != null && !recResp.getItems().isEmpty()) {
            resp.setProducts(recResp.getItems());
            resp.setAnswer(buildChatAnswerFromProducts(recResp.getItems()));
        }
        return ResponseEntity.ok(ApiResponse.ok(resp));
    }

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
            BigDecimal price = item != null ? item.getPrice() : null;
            sb.append(INDENT).append(" **").append(title).append("**");
            if (!brand.isEmpty()) {
                sb.append(INDENT).append("品牌：").append(brand);
            }
            if (price != null) {
                sb.append(INDENT).append("价格：¥").append(price.stripTrailingZeros().toPlainString());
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

    /**
     * 智能商品推荐接口
     * 根据场景和查询词生成结构化推荐列表
     *
     * @param request 推荐条件
     * @return 推荐商品列表
     */
    @PostMapping("/assistant/recommendations")
    public ResponseEntity<ApiResponse<RecommendationResponse>> recommend(@Valid @RequestBody RecommendationRequest request) {
        RecommendationResponse response = recommendationService.recommend(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * 个性化商品推荐接口
     * 根据用户画像（浏览、收藏）生成推荐
     *
     * @param userId 用户ID
     * @return 推荐商品列表
     */
    @GetMapping("/assistant/recommendations/personalized")
    public ResponseEntity<ApiResponse<RecommendationResponse>> recommendPersonalized(@RequestParam Long userId) {
        RecommendationResponse response = recommendationService.getPersonalizedRecommendations(userId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * 每日精选推荐接口
     *
     * @return 推荐商品列表
     */
    @GetMapping("/assistant/recommendations/daily-picks")
    public ResponseEntity<ApiResponse<RecommendationResponse>> recommendDailyPicks() {
        RecommendationResponse response = recommendationService.getDailyPicks();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
