package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallProductClient;
import cn.net.susan.sra.client.dto.ProductDetailDTO;
import cn.net.susan.sra.client.dto.ProductDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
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

    @Mock
    private MallProductClient mallProductClient;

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
        
        recommendationService = new RecommendationService(chatClientBuilder, vectorStore, redisTemplate, recommendationProperties, mallProductClient);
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

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1","title":"Keyboard 1","price":100,"inStock":true}
                ]
                """);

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

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1001","title":"Product 1"}
                ]
                """);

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

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1001","title":"Product 1","spec":""}
                ]
                """);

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

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1001","title":""}
                ]
                """);

        RecommendationResponse response = recommendationService.recommendDailyPicks();

        assertEquals(1, response.getItems().size());
        assertEquals("华为笔记本 MateBook 14", response.getItems().get(0).getTitle());
    }

    @Test
    void recommendDailyPicks_shouldOverridePriceAndStockFromMall_whenGeneratedFieldsInvalid() {
        Document doc1 = new Document("id1", "商品名称: 小米笔记本\n描述: test", Map.of(
                "id", 1001L,
                "name", "小米笔记本",
                "brand", "小米"
        ));

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1001","title":"小米笔记本 小米","spec":"","price":0,"inStock":false}
                ]
                """);

        ProductDTO p = new ProductDTO();
        p.setId(1001L);
        p.setName("小米笔记本");
        p.setBrandName("小米");
        p.setModel("i5/16G/512G");
        p.setPrice(new BigDecimal("4999.00"));
        p.setRemainQuantity(20);
        p.setSaleCount(248);
        when(mallProductClient.findByIds(any())).thenReturn(List.of(p));

        RecommendationResponse response = recommendationService.recommendDailyPicks();

        assertEquals(1, response.getItems().size());
        ProductRecommendationItem item = response.getItems().get(0);
        assertEquals("1001", item.getProductId());
        assertEquals("小米笔记本", item.getTitle());
        assertEquals("", item.getBrand());
        assertEquals("i5/16G/512G", item.getSpec());
        assertEquals(new BigDecimal("4999.00"), item.getPrice());
        assertEquals(20, item.getRemainQuantity());
        assertTrue(item.isInStock());
        assertEquals(248, item.getSaleCount());
    }

    @Test
    void recommendDailyPicks_shouldOverrideSpecFromMall_whenSpecIsPlaceholder() {
        Document doc1 = new Document("id1", "商品名称: 小米笔记本\n描述: test", Map.of(
                "id", 1001L,
                "name", "小米笔记本",
                "brand", "小米"
        ));

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1001","title":"小米笔记本 小米","spec":"未提供具体配置 但属主流笔记本品类"}
                ]
                """);

        ProductDTO p = new ProductDTO();
        p.setId(1001L);
        p.setName("小米笔记本");
        p.setBrandName("小米");
        p.setModel("R5/16G/512G");
        when(mallProductClient.findByIds(any())).thenReturn(List.of(p));

        RecommendationResponse response = recommendationService.recommendDailyPicks();

        assertEquals(1, response.getItems().size());
        assertEquals("R5/16G/512G", response.getItems().get(0).getSpec());
    }

    @Test
    void recommendDailyPicks_shouldExtractSpecFromMallDetail_whenModelMissing() {
        Document doc1 = new Document("id1", "商品名称: 小米笔记本\n描述: test", Map.of(
                "id", 1001L,
                "name", "小米笔记本",
                "brand", "小米"
        ));

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1001","title":"小米笔记本 小米","spec":"未提供具体配置 但属主流笔记本品类"}
                ]
                """);

        ProductDTO p = new ProductDTO();
        p.setId(1001L);
        p.setName("小米笔记本");
        p.setBrandName("小米");
        p.setModel(null);
        when(mallProductClient.findByIds(any())).thenReturn(List.of(p));

        ProductDetailDTO detail = new ProductDetailDTO();
        detail.setProductId(1001L);
        detail.setDetail("Intel i5-1240P 16GB 512GB SSD");
        when(mallProductClient.findDetailById(1001L)).thenReturn(detail);

        RecommendationResponse response = recommendationService.recommendDailyPicks();

        assertEquals(1, response.getItems().size());
        assertEquals("i5-1240P/16G/512G", response.getItems().get(0).getSpec());
    }

    @Test
    void recommendDailyPicks_shouldDeduplicate_whenModelReturnsDuplicates() {
        Document doc1 = new Document("id1", "Product 1 Text", Map.of("id", 1001L, "name", "商品1"));
        Document doc2 = new Document("id2", "Product 2 Text", Map.of("id", 1002L, "name", "商品2"));
        Document doc3 = new Document("id3", "Product 3 Text", Map.of("id", 1003L, "name", "商品3"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1, doc2, doc3));

        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1001","title":"商品1"},
                  {"productId":"1001","title":"商品1"},
                  {"productId":"1001","title":"商品1"}
                ]
                """);

        RecommendationResponse response = recommendationService.recommendDailyPicks();

        assertEquals(3, response.getItems().size());
        List<String> ids = response.getItems().stream().map(ProductRecommendationItem::getProductId).toList();
        assertTrue(ids.containsAll(List.of("1001", "1002", "1003")));
    }

    @Test
    void recommendPersonalized_shouldUseHotProductsQuery() {
        // Arrange
        Long userId = 1L;

        // Mock Vector Store
        Document doc1 = new Document("Keyboard 1");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1));

        // Mock Chat Client
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);

        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1","title":"Keyboard 1"}
                ]
                """);

        // Act
        RecommendationResponse response = recommendationService.recommendPersonalized(userId);

        // Assert
        assertEquals(1, response.getItems().size());
        
        // Verify Vector Store Search Query uses default hot products
        ArgumentCaptor<SearchRequest> searchRequestCaptor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(searchRequestCaptor.capture());
        String searchQuery = searchRequestCaptor.getValue().getQuery();
        assertEquals("热门商品", searchQuery);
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

    @Test
    void recommendDailyPicks_shouldFallbackToMallProducts_whenVectorStoreEmpty() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        ProductDTO p1 = new ProductDTO();
        p1.setId(1001L);
        p1.setName("真实商品1");
        ProductDTO p2 = new ProductDTO();
        p2.setId(1002L);
        p2.setName("真实商品2");
        ProductDTO p3 = new ProductDTO();
        p3.setId(1003L);
        p3.setName("真实商品3");

        ResponsePageEntity<ProductDTO> page = new ResponsePageEntity<>();
        page.setList(List.of(p1, p2, p3));
        when(mallProductClient.searchByPage(any())).thenReturn(page);

        RecommendationResponse response = recommendationService.recommendDailyPicks();

        assertEquals(3, response.getItems().size());
        assertEquals("1001", response.getItems().get(0).getProductId());
    }

    @Test
    void recommendPersonalized_shouldFallbackToMallProducts_whenVectorStoreEmpty() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        ProductDTO p1 = new ProductDTO();
        p1.setId(2001L);
        p1.setName("真实商品A");
        ProductDTO p2 = new ProductDTO();
        p2.setId(2002L);
        p2.setName("真实商品B");
        ProductDTO p3 = new ProductDTO();
        p3.setId(2003L);
        p3.setName("真实商品C");

        ResponsePageEntity<ProductDTO> page = new ResponsePageEntity<>();
        page.setList(List.of(p1, p2, p3));
        when(mallProductClient.searchByPage(any())).thenReturn(page);

        RecommendationResponse response = recommendationService.recommendPersonalized(1L);

        assertEquals(3, response.getItems().size());
        List<String> ids = response.getItems().stream().map(ProductRecommendationItem::getProductId).toList();
        org.junit.jupiter.api.Assertions.assertTrue(ids.containsAll(List.of("2001", "2002", "2003")));
    }

    @Test
    void getDailyPicks_shouldGenerateAndCache_whenCacheMiss() {
        when(valueOperations.get(anyString())).thenReturn(null);

        ProductRecommendationItem item = new ProductRecommendationItem();
        item.setProductId("1001");
        item.setTitle("Product 1");
        RecommendationResponse generated = new RecommendationResponse(List.of(item));

        RecommendationService spyService = spy(recommendationService);
        doReturn(generated).when(spyService).recommendDailyPicks();

        RecommendationResponse response = spyService.getDailyPicks();

        assertEquals(1, response.getItems().size());
        assertEquals("1001", response.getItems().get(0).getProductId());
        verify(valueOperations).set(anyString(), any());
    }

    @Test
    void getDailyPicks_shouldDeduplicateAndSanitizeCoverUrl_whenCacheDirty() {
        ProductRecommendationItem i1 = new ProductRecommendationItem();
        i1.setProductId("1832698091467509760");
        i1.setTitle("苹果笔记本");
        i1.setCoverUrl(" `http://example.com/a.png` ");
        ProductRecommendationItem i2 = new ProductRecommendationItem();
        i2.setProductId("1832698091467509760");
        i2.setTitle("苹果笔记本");
        i2.setCoverUrl("`http://example.com/a.png`");

        when(valueOperations.get(anyString())).thenReturn(List.of(i1, i2));

        ProductDTO p2 = new ProductDTO();
        p2.setId(1002L);
        p2.setName("真实商品2");
        ProductDTO p3 = new ProductDTO();
        p3.setId(1003L);
        p3.setName("真实商品3");
        ResponsePageEntity<ProductDTO> page = new ResponsePageEntity<>();
        page.setList(List.of(p2, p3));
        when(mallProductClient.searchByPage(any())).thenReturn(page);

        RecommendationResponse response = recommendationService.getDailyPicks();

        assertEquals(3, response.getItems().size());
        assertEquals("http://example.com/a.png", response.getItems().get(0).getCoverUrl());
        assertEquals("1832698091467509760", response.getItems().get(0).getProductId());
    }

    @Test
    void getPersonalizedRecommendations_shouldGenerateAndCache_whenCacheMiss() {
        Long userId = 1L;
        when(valueOperations.get(anyString())).thenReturn(null);

        ProductRecommendationItem item = new ProductRecommendationItem();
        item.setProductId("2002");
        item.setTitle("Product 2");
        RecommendationResponse generated = new RecommendationResponse(List.of(item));

        RecommendationService spyService = spy(recommendationService);
        doReturn(generated).when(spyService).recommendPersonalized(userId);

        RecommendationResponse response = spyService.getPersonalizedRecommendations(userId);

        assertEquals(1, response.getItems().size());
        assertEquals("2002", response.getItems().get(0).getProductId());
        verify(valueOperations).set(anyString(), any());
    }

    @Test
    void shouldFallbackToDocuments_whenModelReturnsInvalidJson() {
        RecommendationRequest request = new RecommendationRequest();
        request.setScene("Office");
        request.setQuery("Keyboard");

        Document doc1 = new Document("id1", "Product 1 Text", Map.of("id", 1001L, "name", "商品1"));
        Document doc2 = new Document("id2", "Product 2 Text", Map.of("id", 1002L, "name", "商品2"));
        Document doc3 = new Document("id3", "Product 3 Text", Map.of("id", 1003L, "name", "商品3"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc1, doc2, doc3));

        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn("""
                [
                  {"productId":"1001","title":"商品1" "reason":"bad json"}
                ]
                """);

        RecommendationResponse response = recommendationService.recommend(request);

        assertEquals(3, response.getItems().size());
        List<String> ids = response.getItems().stream().map(ProductRecommendationItem::getProductId).toList();
        assertTrue(ids.containsAll(List.of("1001", "1002", "1003")));
    }
}
