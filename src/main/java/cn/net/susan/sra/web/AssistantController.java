package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.domain.ChatResponse;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.service.RecommendationService;
import cn.net.susan.sra.service.ShoppingAssistantService;
import jakarta.validation.Valid;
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

    public AssistantController(ShoppingAssistantService shoppingAssistantService,
                               RecommendationService recommendationService) {
        this.shoppingAssistantService = shoppingAssistantService;
        this.recommendationService = recommendationService;
    }

    /**
     * 智能对话接口
     * 支持RAG检索和Function Calling工具调用
     *
     * @param request 用户消息
     * @return AI回复
     */
    @PostMapping("/assistant/chat")
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        String answer = shoppingAssistantService.chat(request);
        return ResponseEntity.ok(new ChatResponse(answer));
    }

    /**
     * 智能商品推荐接口
     * 根据场景和查询词生成结构化推荐列表
     *
     * @param request 推荐条件
     * @return 推荐商品列表
     */
    @PostMapping("/assistant/recommendations")
    public ResponseEntity<RecommendationResponse> recommend(@Valid @RequestBody RecommendationRequest request) {
        RecommendationResponse response = recommendationService.recommend(request);
        return ResponseEntity.ok(response);
    }

    /**
     * 个性化商品推荐接口
     * 根据用户画像（浏览、收藏）生成推荐
     *
     * @param userId 用户ID
     * @return 推荐商品列表
     */
    @GetMapping("/assistant/recommendations/personalized")
    public ResponseEntity<RecommendationResponse> recommendPersonalized(@RequestParam Long userId) {
        RecommendationResponse response = recommendationService.getPersonalizedRecommendations(userId);
        return ResponseEntity.ok(response);
    }

    /**
     * 每日精选推荐接口
     *
     * @return 推荐商品列表
     */
    @GetMapping("/assistant/recommendations/daily-picks")
    public ResponseEntity<RecommendationResponse> recommendDailyPicks() {
        RecommendationResponse response = recommendationService.getDailyPicks();
        return ResponseEntity.ok(response);
    }
}

