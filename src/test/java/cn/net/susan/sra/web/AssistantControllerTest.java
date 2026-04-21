package cn.net.susan.sra.web;

import cn.net.susan.sra.config.IntentRouterProperties;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.domain.ChatSessionInfo;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.domain.SendMessageRequest;
import cn.net.susan.sra.user.UserContext;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.service.CartService;
import cn.net.susan.sra.service.ChatSessionService;
import cn.net.susan.sra.service.MemoryService;
import cn.net.susan.sra.service.RecommendationService;
import cn.net.susan.sra.service.RateLimiterService;
import cn.net.susan.sra.service.ShoppingAssistantService;
import cn.net.susan.sra.user.UserContextHolder;
import cn.net.susan.sra.workflow.ConversationWorkflowService;
import cn.net.susan.sra.workflow.ConversationWorkflowType;
import cn.net.susan.sra.workflow.WorkflowChatResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;

@WebMvcTest(controllers = AssistantController.class)
@Import(AssistantControllerTest.RouterTestConfig.class)
/**
 * Web 控制器：AssistantControllerTest
 */
class AssistantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ShoppingAssistantService shoppingAssistantService;

    @MockBean
    private RecommendationService recommendationService;

    @MockBean
    private CartService cartService;

    @MockBean
    private MemoryService memoryService;

    @MockBean
    private ConversationWorkflowService conversationWorkflowService;

    @MockBean
    private EmbeddingModel embeddingModel;

    @TestConfiguration
    static class RouterTestConfig {
        @Bean
        public IntentRouterProperties intentRouterProperties() {
            IntentRouterProperties p = new IntentRouterProperties();
            p.setEnabled(true);
            p.setLowConfidenceThreshold(0.10);
            p.setAmbiguousMargin(0.01);
            p.setMaxMessageChars(200);
            return p;
        }
    }

    @BeforeEach
    void setUp() {
        UserContextHolder.set(UserContext.builder().userId(1L).build());
        Mockito.when(conversationWorkflowService.tryHandleActive(anyString(), anyLong(), anyString()))
                .thenReturn(Optional.empty());
        Mockito.when(conversationWorkflowService.tryStart(anyString(), anyLong(), anyString(), Mockito.any(ConversationWorkflowType.class)))
                .thenReturn(Optional.empty());
        Mockito.when(embeddingModel.embed(Mockito.anyString()))
                .thenAnswer(inv -> embedForRouter(String.valueOf(inv.getArgument(0))));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void should_create_session_when_request_valid() throws Exception {
        ChatSession session = new ChatSession();
        session.setSessionId("sid-123");
        Mockito.when(chatSessionService.createSession()).thenReturn(session);

        mockMvc.perform(post("/api/assistant/sessions")
                        .header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.sessionId").value("sid-123"));
    }

    @Test
    void should_list_sessions_when_logged_in() throws Exception {
        ChatSessionInfo s1 = new ChatSessionInfo();
        s1.setSessionId("sid-1");
        s1.setTitle("会话1");
        Mockito.when(chatSessionService.listSessionInfos("1")).thenReturn(List.of(s1));

        mockMvc.perform(get("/api/assistant/sessions")
                        .header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].sessionId").value("sid-1"))
                .andExpect(jsonPath("$.data[0].title").value("会话1"));
    }

    @Test
    void should_rename_session_when_request_valid() throws Exception {
        Mockito.when(chatSessionService.renameSession("1", "sid-1", "改名后"))
                .thenReturn(Optional.of(new cn.net.susan.sra.memory.ChatSessionDocument()));

        mockMvc.perform(put("/api/assistant/sessions/sid-1/title")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("title", "改名后"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.updated").value(true));
    }

    @Test
    void should_delete_session_when_request_valid() throws Exception {
        Mockito.when(chatSessionService.deleteSession("1", "sid-1")).thenReturn(true);

        mockMvc.perform(delete("/api/assistant/sessions/sid-1")
                        .header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deleted").value(true));
    }

    @Test
    void should_return_answer_when_chat_with_message() throws Exception {
        ChatSession session = new ChatSession();
        session.setSessionId("sid-123");
        Mockito.when(chatSessionService.findSession("sid-123")).thenReturn(Optional.of(session));
        Mockito.when(rateLimiterService.allow(Mockito.anyString())).thenReturn(true);
        Mockito.when(shoppingAssistantService.chat(Mockito.any())).thenReturn("你好，我是你的AI导购助手");

        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-123");
        request.setMessage("你好");

        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value("你好，我是你的AI导购助手"))
                .andExpect(jsonPath("$.data.suggestions").isArray());
    }

    @Test
    void should_return_cart_when_user_wants_first_product() throws Exception {
        ChatRecommendedProduct p = new ChatRecommendedProduct();
        p.setProductId("1001");
        p.setTitle("华为笔记本");
        ChatSession session = new ChatSession();
        session.setSessionId("sid-123");
        session.setLastRecommendedProducts(List.of(p));
        Mockito.when(chatSessionService.findSession("sid-123")).thenReturn(Optional.of(session));
        Mockito.when(rateLimiterService.allow(Mockito.anyString())).thenReturn(true);
        Mockito.when(shoppingAssistantService.handleCartAction(Mockito.eq(1L), Mockito.anyString(), Mockito.anyList()))
                .thenReturn("已为你加入购物车");
        Mockito.when(cartService.queryCart(1L)).thenReturn(new ShoppingCartBuyDTO());

        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-123");
        request.setMessage("我想买第一个商品");

        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value("已为你加入购物车"))
                .andExpect(jsonPath("$.data.cart").exists());
    }

    @Test
    void should_route_to_llm_chat_when_user_requests_gift_with_budget() throws Exception {
        ChatSession session = new ChatSession();
        session.setSessionId("sid-123");
        Mockito.when(chatSessionService.findSession("sid-123")).thenReturn(Optional.of(session));
        Mockito.when(rateLimiterService.allow(Mockito.anyString())).thenReturn(true);
        Mockito.when(shoppingAssistantService.chat(Mockito.any())).thenReturn("为你推荐适合程序员的礼物");

        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-123");
        request.setMessage("我想购买送给程序员男朋友的礼物，预算是5000元。");

        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value(containsString("推荐")));

        Mockito.verify(shoppingAssistantService, never()).handleCartAction(Mockito.anyLong(), Mockito.anyString(), Mockito.anyList());
        Mockito.verify(shoppingAssistantService, never()).handleOrderAction(Mockito.anyLong(), Mockito.anyString());
        Mockito.verify(shoppingAssistantService).chat(Mockito.any());
    }

    @Test
    void should_persist_budget_preference_when_message_contains_budget_limit() throws Exception {
        ChatSession session = new ChatSession();
        session.setSessionId("sid-123");
        Mockito.when(chatSessionService.findSession("sid-123")).thenReturn(Optional.of(session));
        Mockito.when(rateLimiterService.allow(Mockito.anyString())).thenReturn(true);
        Mockito.when(shoppingAssistantService.chat(Mockito.any())).thenReturn("好的");

        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-123");
        request.setMessage("预算5000元以内，推荐一款笔记本");

        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        Mockito.verify(chatSessionService).updateBudgetPreference("sid-123", null, 5000);
    }

    @Test
    void should_route_to_order_action_when_user_confirms_order() throws Exception {
        ChatSession session = new ChatSession();
        session.setSessionId("sid-123");
        Mockito.when(chatSessionService.findSession("sid-123")).thenReturn(Optional.of(session));
        Mockito.when(rateLimiterService.allow(Mockito.anyString())).thenReturn(true);
        Mockito.when(shoppingAssistantService.handleOrderAction(Mockito.eq(12L), Mockito.anyString()))
                .thenReturn("已为你下单成功，订单号：ORDER-001");
        Mockito.when(cartService.queryCart(12L)).thenReturn(new ShoppingCartBuyDTO());

        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-123");
        request.setMessage("我确认订单，请下单购物车已选商品");

        UserContextHolder.set(UserContext.builder().userId(12L).build());
        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "12")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value(containsString("下单成功")))
                .andExpect(jsonPath("$.data.cart").exists());

        Mockito.verify(shoppingAssistantService).handleOrderAction(12L, "我确认订单，请下单购物车已选商品");
        Mockito.verify(shoppingAssistantService, never()).chat(Mockito.any());
    }

    @Test
    void should_route_to_workflow_when_message_is_after_sale() throws Exception {
        ChatSession session = new ChatSession();
        session.setSessionId("sid-123");
        Mockito.when(chatSessionService.findSession("sid-123")).thenReturn(Optional.of(session));
        Mockito.when(rateLimiterService.allow(Mockito.anyString())).thenReturn(true);
        Mockito.when(conversationWorkflowService.tryStart(
                        Mockito.eq("sid-123"),
                        Mockito.eq(1L),
                        Mockito.eq("我要退货退款，订单号：ORDER123"),
                        Mockito.eq(ConversationWorkflowType.AFTER_SALE)
                ))
                .thenReturn(Optional.of(new WorkflowChatResult("已进入售后流程，请补充原因。", false)));

        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-123");
        request.setMessage("我要退货退款，订单号：ORDER123");

        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value("已进入售后流程，请补充原因。"));

        Mockito.verify(shoppingAssistantService, never()).chat(Mockito.any());
        Mockito.verify(shoppingAssistantService, never()).handleCartAction(Mockito.anyLong(), Mockito.anyString(), Mockito.anyList());
        Mockito.verify(shoppingAssistantService, never()).handleOrderAction(Mockito.anyLong(), Mockito.anyString());
    }

    private static float[] embedForRouter(String text) {
        String s = text == null ? "" : text.toLowerCase();
        float[] v = new float[8];
        if (s.contains("退货") || s.contains("退款") || s.contains("售后")) {
            v[0] = 1;
            v[5] = 1;
            return v;
        }
        if (s.contains("评价") || s.contains("评论") || s.contains("打分") || s.contains("评分")) {
            v[0] = 1;
            v[6] = 1;
            return v;
        }
        if (s.contains("改地址") || s.contains("修改地址") || s.contains("收货地址")) {
            v[0] = 1;
            v[7] = 1;
            return v;
        }
        if (s.contains("下单") || s.contains("结算") || s.contains("提交订单") || s.contains("去支付") || s.contains("支付")) {
            v[0] = 1;
            v[4] = 1;
            return v;
        }
        if (s.contains("购物车") || s.contains("加入") || s.contains("添加") || s.contains("移除") || s.contains("删除")
                || s.contains("查询订单") || s.contains("取消订单") || s.contains("确认收货")) {
            v[1] = 1;
            return v;
        }
        if (s.contains("推荐") || s.contains("性价比") || s.contains("适合通勤") || s.contains("降噪")) {
            v[2] = 1;
            return v;
        }
        v[3] = 1;
        return v;
    }

    @Test
    void should_return_answer_including_products_when_recommendations_present() throws Exception {
        ChatSession session = new ChatSession();
        session.setSessionId("sid-123");
        Mockito.when(chatSessionService.findSession("sid-123")).thenReturn(Optional.of(session));
        Mockito.when(rateLimiterService.allow(Mockito.anyString())).thenReturn(true);
        Mockito.when(shoppingAssistantService.chat(Mockito.any())).thenReturn("原始回答");

        ProductRecommendationItem huawei = new ProductRecommendationItem();
        huawei.setProductId("1");
        huawei.setTitle("华为笔记本");
        huawei.setBrand("华为");
        huawei.setSpec("i5/16G/512G");
        huawei.setPrice(new BigDecimal("3999"));

        RecommendationResponse recommendationResponse = new RecommendationResponse(List.of(huawei));
        Mockito.when(recommendationService.recommend(Mockito.any())).thenReturn(recommendationResponse);

        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-123");
        request.setMessage("推荐几款适合程序员的笔记本电脑");

        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value(containsString("华为笔记本")))
                .andExpect(jsonPath("$.data.answer").value(not(containsString("推荐商品："))))
                .andExpect(jsonPath("$.data.products").isArray())
                .andExpect(jsonPath("$.data.products[0].title").value("华为笔记本"));
    }

    @Test
    void should_return_400_when_chat_without_message() throws Exception {
        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-123");

        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void should_return_404_when_session_not_found() throws Exception {
        Mockito.when(chatSessionService.findSession("sid-404")).thenReturn(Optional.empty());

        SendMessageRequest request = new SendMessageRequest();
        request.setSessionId("sid-404");
        request.setMessage("你好");

        mockMvc.perform(post("/api/assistant/chat")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
    }

    @Test
    void should_return_recommendations_when_request_valid() throws Exception {
        RecommendationRequest request = new RecommendationRequest();
        request.setScene("HOME_PAGE");
        request.setQuery("程序员机械键盘");

        Mockito.when(recommendationService.recommend(Mockito.any()))
                .thenAnswer(invocation -> cn.net.susan.sra.TestFixtures.recommendationResponse());

        mockMvc.perform(post("/api/assistant/recommendations")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items").isArray());
    }

    @Test
    void should_return_daily_picks() throws Exception {
        Mockito.when(recommendationService.getDailyPicks())
                .thenReturn(cn.net.susan.sra.TestFixtures.recommendationResponse());

        mockMvc.perform(get("/api/assistant/recommendations/daily-picks")
                        .header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items").isArray());
    }

    @Test
    void should_return_personalized_recommendations() throws Exception {
        Mockito.when(recommendationService.getPersonalizedRecommendations(Mockito.anyLong()))
                .thenReturn(cn.net.susan.sra.TestFixtures.recommendationResponse());

        mockMvc.perform(get("/api/assistant/recommendations/personalized")
                        .header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items").isArray());
    }

    @MockBean
    private ChatSessionService chatSessionService;

    @MockBean
    private RateLimiterService rateLimiterService;
}
