package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.user.UserContext;
import cn.net.susan.sra.tool.CartTools;
import cn.net.susan.sra.tool.OrderTools;
import cn.net.susan.sra.tool.ProductTools;
import cn.net.susan.sra.user.UserContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.QuestionAnswerAdvisor;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/**
 * 业务服务：ShoppingAssistantServiceTest
 */
class ShoppingAssistantServiceTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock
    private VectorStore vectorStore;

    @Mock
    private RagService ragService;

    @Mock
    private PromptService promptService;

    @Mock
    private ProductTools productTools;

    @Mock
    private CartTools cartTools;

    @Mock
    private OrderTools orderTools;

    @Mock
    private ChatSessionService chatSessionService;

    @Mock
    private MemoryService memoryService;

    @Mock
    private Environment environment;

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;

    @Mock
    private ChatClient.CallResponseSpec responseSpec;

    private ShoppingAgentService shoppingAgentService;

    @BeforeEach
    void setUp() {
        UserContextHolder.set(UserContext.builder().userId(1L).build());
        when(memoryService.applyMemory(any(ChatClient.ChatClientRequestSpec.class), nullable(String.class))).thenAnswer(invocation -> invocation.getArgument(0));
        shoppingAgentService = new ShoppingAgentService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools, chatSessionService, memoryService, environment);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void chat_shouldReturnResponse_whenCalled() {
        // Arrange
        ChatRequest request = new ChatRequest();
        request.setMessage("Is iPhone 15 in stock?");
        when(promptService.buildSystemPrompt(null, 1L, null)).thenReturn("system");
        when(promptService.buildUserPrompt(1L, "Is iPhone 15 in stock?")).thenReturn("[userId:1]\nIs iPhone 15 in stock?");
        when(promptService.buildToolAwarePrompt("[userId:1]\nIs iPhone 15 in stock?")).thenReturn("[userId:1]\nIs iPhone 15 in stock?");
        when(promptService.shouldSkipRagAdvisorForToolFlow("[userId:1]\nIs iPhone 15 in stock?")).thenReturn(false);
        when(ragService.buildChatSearchRequest(anyString(), any(), any())).thenReturn(SearchRequest.builder().query("q").topK(1).build());

        // Mock Chat Client Fluent API
        when(chatClientBuilder.defaultTools(productTools, cartTools, orderTools)).thenReturn(chatClientBuilder);
        when(chatClientBuilder.defaultSystem(anyString())).thenReturn(chatClientBuilder);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(any(QuestionAnswerAdvisor.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        
        String expectedResponse = "Yes, iPhone 15 is in stock.";
        when(responseSpec.content()).thenReturn(expectedResponse);

        // Act
        String actualResponse = shoppingAgentService.chat(request);

        // Assert
        assertEquals(expectedResponse, actualResponse);
    }

    @Test
    void chat_shouldSkipRagAdvisor_whenExplicitToolInvocationPresent() {
        ChatRequest request = new ChatRequest();
        request.setMessage("我确认订单，请根据购物车已选商品下单，并调用 submitOrderFromSelectedCartItemsDetailed。");
        when(promptService.buildSystemPrompt(null, 1L, null)).thenReturn("system");
        when(promptService.buildUserPrompt(1L, "我确认订单，请根据购物车已选商品下单，并调用 submitOrderFromSelectedCartItemsDetailed。"))
                .thenReturn("[userId:1]\n我确认订单，请根据购物车已选商品下单，并调用 submitOrderFromSelectedCartItemsDetailed。");
        when(promptService.buildToolAwarePrompt("[userId:1]\n我确认订单，请根据购物车已选商品下单，并调用 submitOrderFromSelectedCartItemsDetailed。"))
                .thenReturn("[userId:1]\n我确认订单，请根据购物车已选商品下单，并调用 submitOrderFromSelectedCartItemsDetailed。");
        when(promptService.shouldSkipRagAdvisorForToolFlow("[userId:1]\n我确认订单，请根据购物车已选商品下单，并调用 submitOrderFromSelectedCartItemsDetailed。"))
                .thenReturn(true);

        when(chatClientBuilder.defaultTools(productTools, cartTools, orderTools)).thenReturn(chatClientBuilder);
        when(chatClientBuilder.defaultSystem(anyString())).thenReturn(chatClientBuilder);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn("OK");

        String actualResponse = shoppingAgentService.chat(request);

        assertEquals("OK", actualResponse);
        verify(requestSpec, never()).advisors(any(QuestionAnswerAdvisor.class));
    }
}
