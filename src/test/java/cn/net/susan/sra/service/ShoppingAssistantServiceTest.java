package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.tool.CartTools;
import cn.net.susan.sra.tool.OrderTools;
import cn.net.susan.sra.tool.ProductTools;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.QuestionAnswerAdvisor;
import org.springframework.ai.vectorstore.VectorStore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
    private ProductTools productTools;

    @Mock
    private CartTools cartTools;

    @Mock
    private OrderTools orderTools;

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;

    @Mock
    private ChatClient.CallResponseSpec responseSpec;

    private ShoppingAssistantService shoppingAssistantService;

    @BeforeEach
    void setUp() {
        shoppingAssistantService = new ShoppingAssistantService(chatClientBuilder, vectorStore, productTools, cartTools, orderTools);
    }

    @Test
    void chat_shouldReturnResponse_whenCalled() {
        // Arrange
        ChatRequest request = new ChatRequest();
        request.setMessage("Is iPhone 15 in stock?");

        // Mock Chat Client Fluent API
        when(chatClientBuilder.defaultTools(productTools, cartTools, orderTools)).thenReturn(chatClientBuilder);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(any(QuestionAnswerAdvisor.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        
        String expectedResponse = "Yes, iPhone 15 is in stock.";
        when(responseSpec.content()).thenReturn(expectedResponse);

        // Act
        String actualResponse = shoppingAssistantService.chat(request);

        // Assert
        assertEquals(expectedResponse, actualResponse);
    }

    @Test
    void chat_shouldSkipRagAdvisor_whenExplicitToolInvocationPresent() {
        ChatRequest request = new ChatRequest();
        request.setMessage("我确认订单，请根据购物车已选商品下单，并调用 submitOrderFromSelectedCartItemsDetailed。");
        request.setUserId("1");

        when(chatClientBuilder.defaultTools(productTools, cartTools, orderTools)).thenReturn(chatClientBuilder);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn("OK");

        String actualResponse = shoppingAssistantService.chat(request);

        assertEquals("OK", actualResponse);
        verify(requestSpec, never()).advisors(any(QuestionAnswerAdvisor.class));
    }
}
