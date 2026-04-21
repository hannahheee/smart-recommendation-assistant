package cn.net.susan.sra.web;

import cn.net.susan.sra.config.IntentRouterProperties;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.domain.ChatSessionDeleteResponse;
import cn.net.susan.sra.domain.ChatSessionInfo;
import cn.net.susan.sra.domain.ChatSessionRenameResponse;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.domain.SendMessageRequest;
import cn.net.susan.sra.domain.SendMessageResponse;
import cn.net.susan.sra.service.CartService;
import cn.net.susan.sra.service.ChatSessionService;
import cn.net.susan.sra.service.MemoryService;
import cn.net.susan.sra.service.RateLimiterService;
import cn.net.susan.sra.service.RecommendationService;
import cn.net.susan.sra.service.ShoppingAssistantService;
import cn.net.susan.sra.service.AssistantOrchestratorService;
import cn.net.susan.sra.workflow.ConversationWorkflowService;
import cn.net.susan.sra.user.UserContextHolder;
import jakarta.validation.Valid;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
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
    private final ChatSessionService chatSessionService;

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
                               MemoryService memoryService,
                               ConversationWorkflowService conversationWorkflowService,
                               EmbeddingModel embeddingModel,
                               IntentRouterProperties intentRouterProperties) {
        this.recommendationService = recommendationService;
        this.chatSessionService = chatSessionService;
        this.assistantOrchestratorService = new AssistantOrchestratorService(
                shoppingAssistantService,
                recommendationService,
                chatSessionService,
                rateLimiterService,
                cartService,
                memoryService,
                conversationWorkflowService,
                embeddingModel,
                intentRouterProperties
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

    @GetMapping("/assistant/sessions")
    public List<ChatSessionInfo> listSessions() {
        return chatSessionService.listSessionInfos(UserContextHolder.getUserIdString());
    }

    @PutMapping("/assistant/sessions/{sessionId}/title")
    public ChatSessionRenameResponse renameSession(@PathVariable("sessionId") String sessionId, @RequestBody java.util.Map<String, Object> body) {
        String title = body != null && body.get("title") != null ? String.valueOf(body.get("title")) : null;
        boolean updated = chatSessionService.renameSession(UserContextHolder.getUserIdString(), sessionId, title).isPresent();
        return new ChatSessionRenameResponse(updated);
    }

    @DeleteMapping("/assistant/sessions/{sessionId}")
    public ChatSessionDeleteResponse deleteSession(@PathVariable("sessionId") String sessionId) {
        boolean deleted = chatSessionService.deleteSession(UserContextHolder.getUserIdString(), sessionId);
        return new ChatSessionDeleteResponse(deleted);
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
        return assistantOrchestratorService.chat(sessionId, UserContextHolder.getUserIdString(), message);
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
        return recommendationService.recommend(request);
    }

    /**
     * 个性化商品推荐接口
     * 根据用户画像（浏览、收藏）生成推荐
     *
     * @return 推荐商品列表
     */
    @GetMapping("/assistant/recommendations/personalized")
    public RecommendationResponse recommendPersonalized() {
        return recommendationService.getPersonalizedRecommendations(UserContextHolder.getUserId());
    }

    /**
     * 每日精选推荐接口
     *
     * @return 推荐商品列表
     */
    @GetMapping("/assistant/recommendations/daily-picks")
    public RecommendationResponse recommendDailyPicks() {
        return recommendationService.getDailyPicks();
    }
}
