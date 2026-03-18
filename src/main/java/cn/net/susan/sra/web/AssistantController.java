package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.domain.SendMessageRequest;
import cn.net.susan.sra.domain.SendMessageResponse;
import cn.net.susan.sra.service.CartService;
import cn.net.susan.sra.service.ChatHistoryService;
import cn.net.susan.sra.service.ChatSessionService;
import cn.net.susan.sra.service.RateLimiterService;
import cn.net.susan.sra.service.RecommendationService;
import cn.net.susan.sra.service.ShoppingAssistantService;
import cn.net.susan.sra.service.AssistantOrchestratorService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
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
@Slf4j
public class AssistantController {

    private final RecommendationService recommendationService;
    private final AssistantOrchestratorService assistantOrchestratorService;

    /**
     * 构造方法
     *
     * @param shoppingAssistantService 智能对话服务
     * @param recommendationService    商品推荐服务
     * @param chatSessionService       会话管理服务
     * @param rateLimiterService       限流服务
     * @param cartService              购物车服务
     */
    public AssistantController(ShoppingAssistantService shoppingAssistantService,
                               RecommendationService recommendationService,
                               ChatSessionService chatSessionService,
                               RateLimiterService rateLimiterService,
                               CartService cartService,
                               ChatHistoryService chatHistoryService) {
        this.recommendationService = recommendationService;
        this.assistantOrchestratorService = new AssistantOrchestratorService(
                shoppingAssistantService,
                recommendationService,
                chatSessionService,
                rateLimiterService,
                cartService,
                chatHistoryService
        );
    }

    /**
     * 创建对话会话
     *
     * @return 新建的会话对象
     */
    @PostMapping("/assistant/sessions")
    public ChatSession createSession() {
        return assistantOrchestratorService.createSession();
    }

    /**
     * 用户对话接口
     *
     * @param request 请求体，包含会话ID与用户消息
     * @return 回复内容、推荐商品和快捷建议
     */
    @PostMapping("/assistant/chat")
    public SendMessageResponse chat(@Valid @RequestBody SendMessageRequest request) {
        String sessionId = request.getSessionId();
        String message = request.getMessage();
        return assistantOrchestratorService.chat(sessionId, request.getUserId(), message);
    }

    /**
     * 智能商品推荐接口
     * 根据场景和查询词生成结构化推荐列表
     *
     * @param request 推荐条件
     * @return 推荐商品列表
     */
    @PostMapping("/assistant/recommendations")
    public RecommendationResponse recommend(@Valid @RequestBody RecommendationRequest request) {
        RecommendationResponse response = recommendationService.recommend(request);
        return response;
    }

    /**
     * 个性化商品推荐接口
     * 根据用户画像（浏览、收藏）生成推荐
     *
     * @param userId 用户ID
     * @return 推荐商品列表
     */
    @GetMapping("/assistant/recommendations/personalized")
    public RecommendationResponse recommendPersonalized(@RequestParam Long userId) {
        RecommendationResponse response = recommendationService.getPersonalizedRecommendations(userId);
        return response;
    }

    /**
     * 每日精选推荐接口
     *
     * @return 推荐商品列表
     */
    @GetMapping("/assistant/recommendations/daily-picks")
    public RecommendationResponse recommendDailyPicks() {
        RecommendationResponse response = recommendationService.getDailyPicks();
        return response;
    }
}
