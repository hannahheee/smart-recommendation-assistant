package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.service.RecommendationService;
import cn.net.susan.sra.service.ShoppingAssistantService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AssistantController.class)
class AssistantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ShoppingAssistantService shoppingAssistantService;

    @MockBean
    private RecommendationService recommendationService;

    @Test
    void should_return_answer_when_chat_with_message() throws Exception {
        ChatRequest request = new ChatRequest();
        request.setMessage("帮我推荐一款键盘");
        Mockito.when(shoppingAssistantService.chat(Mockito.any())).thenReturn("推荐 Keychron K2 Pro");

        mockMvc.perform(post("/api/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("推荐 Keychron K2 Pro"));
    }

    @Test
    void should_return_400_when_chat_without_message() throws Exception {
        ChatRequest request = new ChatRequest();

        mockMvc.perform(post("/api/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void should_return_recommendations_when_request_valid() throws Exception {
        RecommendationRequest request = new RecommendationRequest();
        request.setScene("HOME_PAGE");
        request.setQuery("程序员机械键盘");

        Mockito.when(recommendationService.recommend(Mockito.any()))
                .thenAnswer(invocation -> cn.net.susan.sra.TestFixtures.recommendationResponse());

        mockMvc.perform(post("/api/assistant/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void should_return_daily_picks() throws Exception {
        Mockito.when(recommendationService.getDailyPicks())
                .thenReturn(cn.net.susan.sra.TestFixtures.recommendationResponse());

        mockMvc.perform(get("/api/assistant/recommendations/daily-picks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void should_return_personalized_recommendations() throws Exception {
        Mockito.when(recommendationService.getPersonalizedRecommendations(Mockito.anyLong()))
                .thenReturn(cn.net.susan.sra.TestFixtures.recommendationResponse());

        mockMvc.perform(get("/api/assistant/recommendations/personalized")
                        .param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }
}

