package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallUserClient;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import cn.net.susan.sra.client.dto.UserBrowsingHistoryDTO;
import cn.net.susan.sra.client.dto.UserCollectionDTO;
import cn.net.susan.sra.config.RecommendationProperties;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.ParameterizedTypeReference;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/**
 * 业务服务：RecommendationServiceTest
 */
class RecommendationServiceTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock
    private VectorStore vectorStore;
    
    @Mock
    private MallUserClient mallUserClient;

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;

    @Mock
    private ChatClient.CallResponseSpec responseSpec;

    @Mock
    private org.springframework.data.redis.core.RedisTemplate<String, Object> redisTemplate;

    @Mock
    private org.springframework.data.redis.core.ValueOperations<String, Object> valueOperations;

    @Mock
    private RecommendationProperties recommendationProperties;

    private RecommendationService recommendationService;

    @BeforeEach
    void setUp() {
        // Mock Redis ops
        if (redisTemplate != null) {
            org.mockito.Mockito.lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        }
        
        // Mock default properties
        org.mockito.Mockito.lenient().when(recommendationProperties.getDailyPicks()).thenReturn(new ArrayList<>());
        org.mockito.Mockito.lenient().when(recommendationProperties.getPersonalized()).thenReturn(new ArrayList<>());
        
        recommendationService = new RecommendationService(chatClientBuilder, vectorStore, mallUserClient, redisTemplate, recommendationProperties);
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
    void recommendDailyPicks_shouldEnrichMetadata() {
        // Arrange
        // Mock Vector Store with metadata
        Document doc1 = new Document("id1", "Product 1 Text", Map.of(
            "id", 1001L,
            "coverUrl", "http://example.com/img.jpg",
            "spec", "i5/16G/512G",
            "brand", "华为",
            "saleCount", 500,
            "remainQuantity", 7
        ));
        
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));

        // Mock Chat Client
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        ProductRecommendationItem item = new ProductRecommendationItem();
        item.setProductId("1001"); // LLM returns ID as string matching metadata
        item.setTitle("Product 1");
        
        when(responseSpec.entity(any(ParameterizedTypeReference.class))).thenReturn(List.of(item));

        // Act
        RecommendationResponse response = recommendationService.recommendDailyPicks();

        // Assert
        assertEquals(1, response.getItems().size());
        ProductRecommendationItem resultItem = response.getItems().get(0);
        assertEquals("1001", resultItem.getProductId());
        assertEquals("http://example.com/img.jpg", resultItem.getCoverUrl());
        assertEquals("i5/16G/512G", resultItem.getSpec());
        assertEquals(500, resultItem.getSaleCount());
        assertEquals("华为", resultItem.getBrand());
        assertEquals(7, resultItem.getRemainQuantity());
        assertTrue(resultItem.isInStock());
    }

    @Test
    void recommendDailyPicks_shouldUseModelAsSpec_whenSpecMissing() {
        Document doc1 = new Document("id1", "商品名称: X\n型号: i7/16G/1T\n描述: test", Map.of(
                "id", 1001L,
                "model", "i7/16G/1T"
        ));

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        ProductRecommendationItem item = new ProductRecommendationItem();
        item.setProductId("1001");
        item.setTitle("Product 1");
        item.setSpec("");
        when(responseSpec.entity(any(ParameterizedTypeReference.class))).thenReturn(List.of(item));

        RecommendationResponse response = recommendationService.recommendDailyPicks();

        assertEquals(1, response.getItems().size());
        assertEquals("i7/16G/1T", response.getItems().get(0).getSpec());
    }

    @Test
    void recommendDailyPicks_shouldUseMetadataNameAsTitle_whenTitleMissing() {
        Document doc1 = new Document("id1", "商品名称: 华为笔记本\n描述: test", Map.of(
                "id", 1001L,
                "name", "华为笔记本 MateBook 14"
        ));

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        ProductRecommendationItem item = new ProductRecommendationItem();
        item.setProductId("1001");
        item.setTitle("");
        when(responseSpec.entity(any(ParameterizedTypeReference.class))).thenReturn(List.of(item));

        RecommendationResponse response = recommendationService.recommendDailyPicks();

        assertEquals(1, response.getItems().size());
        assertEquals("华为笔记本 MateBook 14", response.getItems().get(0).getTitle());
    }

    @Test
    void recommendPersonalized_shouldUseUserHistory() {
        // Arrange
        Long userId = 1L;

        // Mock MallUserClient Browsing History
        ResponsePageEntity<UserBrowsingHistoryDTO> history = new ResponsePageEntity<>();
        UserBrowsingHistoryDTO historyItem = new UserBrowsingHistoryDTO();
        historyItem.setProductName("Gaming Mouse");
        history.setList(List.of(historyItem));
        when(mallUserClient.getBrowsingHistory(userId, 1, 5)).thenReturn(history);

        // Mock MallUserClient Collections
        ResponsePageEntity<UserCollectionDTO> collections = new ResponsePageEntity<>();
        UserCollectionDTO collectionItem = new UserCollectionDTO();
        collectionItem.setProductName("Mechanical Keyboard");
        collections.setList(List.of(collectionItem));
        when(mallUserClient.getCollections(userId, 1, 5)).thenReturn(collections);

        // Mock Vector Store
        Document doc1 = new Document("Keyboard 1");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));

        // Mock Chat Client
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        ProductRecommendationItem item = new ProductRecommendationItem();
        item.setProductId("1");
        item.setTitle("Keyboard 1");
        when(responseSpec.entity(any(ParameterizedTypeReference.class))).thenReturn(List.of(item));

        // Act
        RecommendationResponse response = recommendationService.recommendPersonalized(userId);

        // Assert
        assertEquals(1, response.getItems().size());
        
        // Verify Vector Store Search Query contains user interests
        ArgumentCaptor<SearchRequest> searchRequestCaptor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(searchRequestCaptor.capture());
        String searchQuery = searchRequestCaptor.getValue().getQuery();
        assertTrue(searchQuery.contains("Gaming Mouse"));
        assertTrue(searchQuery.contains("Mechanical Keyboard"));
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
