package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.ParameterizedTypeReference;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock
    private VectorStore vectorStore;

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;

    @Mock
    private ChatClient.CallResponseSpec responseSpec;

    private RecommendationService recommendationService;

    @BeforeEach
    void setUp() {
        recommendationService = new RecommendationService(chatClientBuilder, vectorStore);
    }

    @Test
    void recommend_shouldReturnItems_whenDocumentsFound() {
        // Arrange
        RecommendationRequest request = new RecommendationRequest();
        request.setScene("Office");
        request.setQuery("Keyboard");

        // Mock Vector Store
        Document doc1 = new Document("Keyboard 1");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));

        // Mock Chat Client Fluent API
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        ProductRecommendationItem item = new ProductRecommendationItem();
        item.setProductId("1");
        item.setTitle("Keyboard 1");
        item.setPrice(new BigDecimal("100"));
        
        when(responseSpec.entity(any(ParameterizedTypeReference.class))).thenReturn(List.of(item));

        // Act
        RecommendationResponse response = recommendationService.recommend(request);

        // Assert
        assertEquals(1, response.getItems().size());
        assertEquals("Keyboard 1", response.getItems().get(0).getTitle());
    }

    @Test
    void recommend_shouldReturnEmpty_whenNoDocumentsFound() {
        // Arrange
        RecommendationRequest request = new RecommendationRequest();
        request.setScene("Office");
        request.setQuery("Keyboard");

        // Mock Vector Store
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        // Act
        RecommendationResponse response = recommendationService.recommend(request);

        // Assert
        assertEquals(0, response.getItems().size());
    }
}
