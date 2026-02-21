package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.domain.ChatResponse;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.service.RecommendationService;
import cn.net.susan.sra.service.ShoppingAssistantService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    @PostMapping("/assistant/chat")
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        String answer = shoppingAssistantService.chat(request);
        return ResponseEntity.ok(new ChatResponse(answer));
    }

    @PostMapping("/assistant/recommendations")
    public ResponseEntity<RecommendationResponse> recommend(@Valid @RequestBody RecommendationRequest request) {
        RecommendationResponse response = recommendationService.recommend(request);
        return ResponseEntity.ok(response);
    }
}

