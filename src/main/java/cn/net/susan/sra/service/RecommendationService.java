package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallUserClient;
import cn.net.susan.sra.client.dto.UserBrowsingHistoryDTO;
import cn.net.susan.sra.client.dto.UserCollectionDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import cn.net.susan.sra.config.RecommendationProperties;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 商品推荐服务
 * 基于用户场景和查询意图，利用RAG技术生成个性化商品推荐
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RecommendationService {

    private final ChatClient.Builder chatClientBuilder;
    private final VectorStore vectorStore;
    private final MallUserClient mallUserClient;
    private final org.springframework.data.redis.core.RedisTemplate<String, Object> redisTemplate;
    private final RecommendationProperties recommendationProperties;

    private static final String DAILY_PICKS_CACHE_KEY = "rec:daily_picks";
    private static final String PERSONALIZED_CACHE_PREFIX = "rec:personalized:";
    private static final Pattern MODEL_LINE_PATTERN = Pattern.compile("(?m)^型号:\\s*(.+?)\\s*$");

    /**
     * 获取每日精选（优先读缓存）
     */
    public RecommendationResponse getDailyPicks() {
        // 1. 尝试从Redis读取
        try {
            List<ProductRecommendationItem> cachedItems = (List<ProductRecommendationItem>) redisTemplate.opsForValue().get(DAILY_PICKS_CACHE_KEY);
            if (cachedItems != null && !cachedItems.isEmpty()) {
                log.info("Hit daily picks cache");
                return new RecommendationResponse(cachedItems);
            }
        } catch (Exception e) {
            log.warn("Failed to read daily picks from cache", e);
        }

        // 2. 缓存未命中或异常，直接返回默认配置（降级策略）
        log.info("Cache miss for daily picks, returning default configuration");
        return new RecommendationResponse(recommendationProperties.getDailyPicks());
    }

    /**
     * 获取猜你喜欢（优先读缓存）
     */
    public RecommendationResponse getPersonalizedRecommendations(Long userId) {
        String cacheKey = PERSONALIZED_CACHE_PREFIX + userId;
        
        // 1. 尝试从Redis读取
        try {
            List<ProductRecommendationItem> cachedItems = (List<ProductRecommendationItem>) redisTemplate.opsForValue().get(cacheKey);
            if (cachedItems != null && !cachedItems.isEmpty()) {
                log.info("Hit personalized cache for user {}", userId);
                return new RecommendationResponse(cachedItems);
            }
        } catch (Exception e) {
            log.warn("Failed to read personalized cache for user {}", userId, e);
        }

        // 2. 缓存未命中或异常，直接返回默认配置（降级策略）
        log.info("Cache miss for personalized user {}, returning default configuration", userId);
        return new RecommendationResponse(recommendationProperties.getPersonalized());
    }

    /**
     * 执行商品推荐流程

     * 1. 语义检索：从向量数据库查找相关商品
     * 2. 上下文构建：组装Prompt
     * 3. 结构化生成：要求LLM返回JSON格式推荐列表
     *
     * @param request 推荐请求（包含场景、查询词）
     * @return 结构化的商品推荐列表
     */
/**
 * 执行 recommend
 *
 * @param request 参数
 * @return 返回值
 */
    public RecommendationResponse recommend(RecommendationRequest request) {
        String query = request.getQuery();
        String scene = request.getScene();
        
        // 构造混合查询语句
        String combinedQuery = String.format("场景: %s. 用户需求: %s", scene, query);

        // 1. 从向量数据库检索相关文档 (Top 5)
        List<Document> similarDocuments = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(combinedQuery)
                        .topK(5)
                        .build()
        );

        if (similarDocuments.isEmpty()) {
            return new RecommendationResponse(new ArrayList<>());
        }

        return generateRecommendation(query, scene, similarDocuments);
    }

    /**
     * 个性化商品推荐
     * 基于用户的浏览记录和收藏记录，生成个性化推荐
     *
     * @param userId 用户ID
     * @return 结构化的商品推荐列表
     */
    public RecommendationResponse recommendPersonalized(Long userId) {
        // 1. 获取用户画像数据（浏览记录 + 收藏记录）
        List<String> interests = new ArrayList<>();
        
        try {
            ResponsePageEntity<UserBrowsingHistoryDTO> history = mallUserClient.getBrowsingHistory(userId, 1, 5);
            if (history != null && history.getList() != null) {
                interests.addAll(history.getList().stream()
                        .map(UserBrowsingHistoryDTO::getProductName)
                        .toList());
            }
            
            ResponsePageEntity<UserCollectionDTO> collections = mallUserClient.getCollections(userId, 1, 5);
            if (collections != null && collections.getList() != null) {
                interests.addAll(collections.getList().stream()
                        .map(UserCollectionDTO::getProductName)
                        .toList());
            }
        } catch (Exception e) {
            log.warn("获取用户画像失败，将使用默认推荐策略: {}", e.getMessage());
            // 降级处理：如果没有用户数据，推荐热门商品（这里简化为推荐默认商品）
            // 或者抛出异常，视业务需求而定。这里我们继续，interests 为空
        }

        String userInterestQuery = String.join(", ", interests);
        String query = "基于用户历史兴趣推荐商品";
        String scene = "个性化推荐 (用户感兴趣的商品: " + userInterestQuery + ")";

        // 2. 从向量数据库检索相关文档 (Top 5)
        // 如果没有兴趣数据，就随机推荐或者基于默认查询推荐
        String searchContext = interests.isEmpty() ? "热门商品" : userInterestQuery;
        
        List<Document> similarDocuments = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(searchContext)
                        .topK(5)
                        .build()
        );

        if (similarDocuments.isEmpty()) {
            return new RecommendationResponse(new ArrayList<>());
        }

        return generateRecommendation(query, scene, similarDocuments);
    }

    /**
     * 刷新每日精选缓存
     */
    public void refreshDailyPicksCache() {
        log.info("定时任务：正在刷新每日精选缓存...");
        // 1. 调用LLM生成推荐结果
        RecommendationResponse response = recommendDailyPicks();
        
        // 2. 校验结果并写入Redis缓存
        if (response != null && response.getItems() != null && !response.getItems().isEmpty()) {
            try {
                redisTemplate.opsForValue().set(DAILY_PICKS_CACHE_KEY, response.getItems());
                log.info("每日精选缓存刷新成功");
            } catch (Exception e) {
                log.warn("刷新每日精选缓存失败", e);
            }
        }
    }

    /**
     * 刷新指定用户的个性化推荐缓存
     */
    public void refreshPersonalizedCache(Long userId) {
        log.info("定时任务：正在刷新用户 {} 的个性化推荐缓存...", userId);
        // 1. 调用LLM生成个性化推荐结果
        RecommendationResponse response = recommendPersonalized(userId);
        
        // 2. 校验结果并写入Redis缓存
        if (response != null && response.getItems() != null && !response.getItems().isEmpty()) {
            try {
                String cacheKey = PERSONALIZED_CACHE_PREFIX + userId;
                redisTemplate.opsForValue().set(cacheKey, response.getItems());
                log.info("用户 {} 的个性化推荐缓存刷新成功", userId);
            } catch (Exception e) {
                log.warn("刷新用户 {} 的个性化推荐缓存失败", userId, e);
            }
        }
    }

    /**
     * 内部方法：生成每日精选推荐
     * 不走缓存，强制刷新
     */
    public RecommendationResponse recommendDailyPicks() {
        RecommendationRequest request = new RecommendationRequest();
        request.setScene("每日精选");
        request.setQuery("推荐3个适合今日购买的热门商品，要求性价比高，适合大众");
        return recommend(request);
    }

    private RecommendationResponse generateRecommendation(String query, String scene, List<Document> documents) {
        // 构建LLM上下文
        String context = documents.stream()
                .map(doc -> {
                    Object idObj = doc.getMetadata().get("id");
                    String id = idObj != null ? idObj.toString() : "unknown";
                    return "ID: " + id + "\n" + doc.getText();
                })
                .collect(Collectors.joining("\n\n"));

        // 避免 PromptTemplate 解析错误，转义特殊字符
        if (context != null) context = context.replace("{", "\\{").replace("}", "\\}");
        if (query != null) query = query.replace("{", "\\{").replace("}", "\\}");
        if (scene != null) scene = scene.replace("{", "\\{").replace("}", "\\}");

        // 构建Prompt，要求返回JSON格式
        String prompt = String.format("""
                你是一个智能购物助手。请根据以下商品信息和用户请求，推荐最合适的3个商品。
                
                用户请求: %s
                使用场景: %s
                
                商品信息库:
                %s
                
                请严格按照以下JSON数组格式返回结果，不要包含Markdown标记：
                [
                    \\{
                        "productId": "商品ID (必须严格使用商品信息库中的ID)",
                        "title": "商品名称",
                        "reason": "推荐理由 (解释为什么该商品适合用户需求)",
                        "spec": "规格 (例如：i5/16G/512G、87键红轴、500ml等，尽量简短)",
                        "price": 价格数值,
                        "inStock": true/false (根据库存情况判断)
                    \\}
                ]
                """, query, scene, context);

        ChatClient chatClient = chatClientBuilder.build();
        
        // 调用LLM并解析为对象列表
        List<ProductRecommendationItem> items = chatClient.prompt()
                .user(prompt)
                .call()
                .entity(new ParameterizedTypeReference<List<ProductRecommendationItem>>() {});

        // 填充额外元数据 (封面图、销量等)
        if (items != null) {
            for (ProductRecommendationItem item : items) {
                // 尝试根据ID匹配文档元数据
                documents.stream()
                        .filter(doc -> {
                            Object idObj = doc.getMetadata().get("id");
                            // 增强ID匹配的鲁棒性，忽略首尾空格和大小写
                            return idObj != null && item.getProductId() != null 
                                    && idObj.toString().trim().equalsIgnoreCase(item.getProductId().trim());
                        })
                        .findFirst()
                        .ifPresent(doc -> {
                            if (item.getProductId() == null || item.getProductId().trim().isEmpty()) {
                                Object idObj = doc.getMetadata().get("id");
                                if (idObj != null && !idObj.toString().trim().isEmpty()) {
                                    item.setProductId(idObj.toString().trim());
                                }
                            }
                            if (item.getTitle() == null || item.getTitle().trim().isEmpty()) {
                                String name = null;
                                if (doc.getMetadata().containsKey("name")) {
                                    Object nameObj = doc.getMetadata().get("name");
                                    if (nameObj != null && !nameObj.toString().trim().isEmpty()) {
                                        name = nameObj.toString().trim();
                                    }
                                }
                                if ((name == null || name.isEmpty()) && doc.getMetadata().containsKey("title")) {
                                    Object titleObj = doc.getMetadata().get("title");
                                    if (titleObj != null && !titleObj.toString().trim().isEmpty()) {
                                        name = titleObj.toString().trim();
                                    }
                                }
                                if ((name == null || name.isEmpty()) && doc.getMetadata().containsKey("productName")) {
                                    Object productNameObj = doc.getMetadata().get("productName");
                                    if (productNameObj != null && !productNameObj.toString().trim().isEmpty()) {
                                        name = productNameObj.toString().trim();
                                    }
                                }
                                if (name != null && !name.isEmpty()) {
                                    item.setTitle(name);
                                }
                            }
                            if (doc.getMetadata().containsKey("coverUrl")) {
                                Object coverUrlObj = doc.getMetadata().get("coverUrl");
                                if (coverUrlObj != null && !coverUrlObj.toString().trim().isEmpty()) {
                                    item.setCoverUrl(coverUrlObj.toString());
                                }
                            }
                            if (item.getPrice() == null && doc.getMetadata().containsKey("price")) {
                                Object priceObj = doc.getMetadata().get("price");
                                if (priceObj instanceof Number) {
                                    item.setPrice(BigDecimal.valueOf(((Number) priceObj).doubleValue()));
                                }
                            }
                            Integer remainQuantity = null;
                            if (doc.getMetadata().containsKey("remainQuantity")) {
                                Object remainQuantityObj = doc.getMetadata().get("remainQuantity");
                                if (remainQuantityObj instanceof Number) {
                                    remainQuantity = ((Number) remainQuantityObj).intValue();
                                }
                            }
                            if (remainQuantity != null) {
                                item.setRemainQuantity(remainQuantity);
                                item.setInStock(remainQuantity > 0);
                            }
                            if (item.getSpec() == null || item.getSpec().trim().isEmpty()) {
                                String spec = null;
                                if (doc.getMetadata().containsKey("spec")) {
                                    Object specObj = doc.getMetadata().get("spec");
                                    if (specObj != null && !specObj.toString().trim().isEmpty()) {
                                        spec = specObj.toString().trim();
                                    }
                                }
                                if ((spec == null || spec.isEmpty()) && doc.getMetadata().containsKey("model")) {
                                    Object modelObj = doc.getMetadata().get("model");
                                    if (modelObj != null && !modelObj.toString().trim().isEmpty()) {
                                        spec = modelObj.toString().trim();
                                    }
                                }
                                if (spec == null || spec.isEmpty()) {
                                    String docText = doc.getText();
                                    if (docText != null) {
                                        Matcher m = MODEL_LINE_PATTERN.matcher(docText);
                                        if (m.find()) {
                                            String value = m.group(1) != null ? m.group(1).trim() : "";
                                            if (!value.isEmpty()) {
                                                spec = value;
                                            }
                                        }
                                    }
                                }
                                if (spec != null && !spec.isEmpty()) {
                                    item.setSpec(spec);
                                }
                            }
                            if (doc.getMetadata().containsKey("brand")) {
                                Object brandObj = doc.getMetadata().get("brand");
                                if (brandObj != null && !brandObj.toString().trim().isEmpty()) {
                                    item.setBrand(brandObj.toString());
                                }
                            }
                            if (doc.getMetadata().containsKey("saleCount")) {
                                Object saleCountObj = doc.getMetadata().get("saleCount");
                                if (saleCountObj instanceof Number) {
                                    item.setSaleCount(((Number) saleCountObj).intValue());
                                }
                            }
                        });
                
                // 兜底逻辑：如果图片为空，随机分配一个默认图片
                if (item.getCoverUrl() == null || item.getCoverUrl().trim().isEmpty()) {
                    List<ProductRecommendationItem> defaultItems = recommendationProperties.getDailyPicks();
                    if (defaultItems != null && !defaultItems.isEmpty()) {
                        int randomIndex = (int) (Math.random() * defaultItems.size());
                        item.setCoverUrl(defaultItems.get(randomIndex).getCoverUrl());
                    } else {
                         // 最后的兜底：如果配置也没取到，用 Unsplash 的随机图
                         item.setCoverUrl("https://images.unsplash.com/photo-1505740420928-5e560c06d30e?auto=format&fit=crop&w=300&q=80");
                    }
                }

                // 兜底逻辑：如果销量为空或0，为了演示效果，生成一个随机销量
                if (item.getSaleCount() == null || item.getSaleCount() == 0) {
                    item.setSaleCount(100 + (int)(Math.random() * 2000));
                }
            }
        }

        return new RecommendationResponse(items);
    }
}
