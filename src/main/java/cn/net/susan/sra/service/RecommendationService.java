package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallProductClient;
import cn.net.susan.sra.client.dto.ProductDetailDTO;
import cn.net.susan.sra.client.dto.ProductDTO;
import cn.net.susan.sra.client.dto.ProductSearchConditionDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import cn.net.susan.sra.config.RecommendationProperties;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private final org.springframework.data.redis.core.RedisTemplate<String, Object> redisTemplate;
    private final RecommendationProperties recommendationProperties;
    private final MallProductClient mallProductClient;

    private static final String DAILY_PICKS_CACHE_KEY = "rec:daily_picks";
    private static final String PERSONALIZED_CACHE_PREFIX = "rec:personalized:";
    private static final Pattern MODEL_LINE_PATTERN = Pattern.compile("(?m)^型号:\\s*(.+?)\\s*$");
    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("(?is)<[^>]+>");
    private static final Pattern CPU_PATTERN = Pattern.compile("(?i)\\b(i[3579]\\s*[- ]?\\d{3,5}[a-z]{0,2})\\b|\\b(r[3579]\\s*\\d{3,4}[a-z]{0,2})\\b");
    private static final Pattern RAM_PATTERN = Pattern.compile("(?i)(\\d{1,2})\\s*g\\s*(?:b)?\\s*(?:ram|内存)?");
    private static final Pattern SSD_GB_PATTERN = Pattern.compile("(?i)(\\d{3,4})\\s*g\\s*(?:b)?\\s*(?:ssd|固态|硬盘)");
    private static final Pattern SSD_TB_PATTERN = Pattern.compile("(?i)(\\d)\\s*t\\s*(?:b)?\\s*(?:ssd|固态|硬盘)?");
    private static final int DEFAULT_RECOMMENDATION_SIZE = 3;
    private static final int FALLBACK_PRODUCT_PAGE_SIZE = 30;
    private static final ObjectMapper RECOMMENDATION_OBJECT_MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /**
     * 获取每日精选（优先读缓存）
     */
    public RecommendationResponse getDailyPicks() {
        // 1. 尝试从Redis读取
        try {
            List<ProductRecommendationItem> cachedItems = (List<ProductRecommendationItem>) redisTemplate.opsForValue().get(DAILY_PICKS_CACHE_KEY);
            if (cachedItems != null && !cachedItems.isEmpty()) {
                log.info("Hit daily picks cache");
                List<ProductRecommendationItem> normalized = normalizeItems(cachedItems, "每日精选", null);
                if (!normalized.isEmpty()) {
                    if (shouldRewriteCache(cachedItems, normalized)) {
                        try {
                            redisTemplate.opsForValue().set(DAILY_PICKS_CACHE_KEY, normalized);
                        } catch (Exception e) {
                            log.warn("Failed to self-heal daily picks cache", e);
                        }
                    }
                    return new RecommendationResponse(normalized);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to read daily picks from cache", e);
        }

        // 2. 缓存未命中或异常，尝试在线生成并写回缓存
        try {
            RecommendationResponse generated = recommendDailyPicks();
            List<ProductRecommendationItem> normalized = normalizeItems(generated != null ? generated.getItems() : null, "每日精选", null);
            if (!normalized.isEmpty()) {
                try {
                    redisTemplate.opsForValue().set(DAILY_PICKS_CACHE_KEY, normalized);
                } catch (Exception e) {
                    log.warn("Failed to write daily picks to cache", e);
                }
                return new RecommendationResponse(normalized);
            }
        } catch (Exception e) {
            log.warn("Failed to generate daily picks", e);
        }

        // 3. 仍不可用时返回默认配置（降级策略）
        log.info("Daily picks unavailable, returning default configuration");
        return new RecommendationResponse(normalizeItems(recommendationProperties.getDailyPicks(), "每日精选", null));
    }

    /**
     * 获取猜你喜欢（优先读缓存）
     */
    public RecommendationResponse getPersonalizedRecommendations(Long userId) {
        if (userId == null) {
            return new RecommendationResponse(normalizeItems(recommendationProperties.getPersonalized(), "个性化推荐", null));
        }
        String cacheKey = PERSONALIZED_CACHE_PREFIX + userId;
        
        // 1. 尝试从Redis读取
        try {
            List<ProductRecommendationItem> cachedItems = (List<ProductRecommendationItem>) redisTemplate.opsForValue().get(cacheKey);
            if (cachedItems != null && !cachedItems.isEmpty()) {
                log.info("Hit personalized cache for user {}", userId);
                List<ProductRecommendationItem> normalized = normalizeItems(cachedItems, "个性化推荐", userId);
                if (!normalized.isEmpty()) {
                    if (shouldRewriteCache(cachedItems, normalized)) {
                        try {
                            redisTemplate.opsForValue().set(cacheKey, normalized);
                        } catch (Exception e) {
                            log.warn("Failed to self-heal personalized cache for user {}", userId, e);
                        }
                    }
                    return new RecommendationResponse(normalized);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to read personalized cache for user {}", userId, e);
        }

        // 2. 缓存未命中或异常，尝试在线生成并写回缓存
        try {
            RecommendationResponse generated = recommendPersonalized(userId);
            List<ProductRecommendationItem> normalized = normalizeItems(generated != null ? generated.getItems() : null, "个性化推荐", userId);
            if (!normalized.isEmpty()) {
                try {
                    redisTemplate.opsForValue().set(cacheKey, normalized);
                } catch (Exception e) {
                    log.warn("Failed to write personalized recommendations to cache for user {}", userId, e);
                }
                return new RecommendationResponse(normalized);
            }
        } catch (Exception e) {
            log.warn("Failed to generate personalized recommendations for user {}", userId, e);
        }

        // 3. 仍不可用时返回默认配置（降级策略）
        log.info("Personalized recommendations unavailable for user {}, returning default configuration", userId);
        return new RecommendationResponse(normalizeItems(recommendationProperties.getPersonalized(), "个性化推荐", userId));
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

        return generateRecommendation(query, scene, similarDocuments, null);
    }

    /**
     * 个性化商品推荐
     * 基于用户的浏览记录和收藏记录，生成个性化推荐
     *
     * @param userId 用户ID
     * @return 结构化的商品推荐列表
     */
    public RecommendationResponse recommendPersonalized(Long userId) {
        String query = "基于用户行为推荐商品";
        String scene = "个性化推荐";
        String searchContext = "热门商品";
        
        List<Document> similarDocuments = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(searchContext)
                        .topK(5)
                        .build()
        );

        if (similarDocuments.isEmpty()) {
            log.info("Personalized vector search empty, falling back to mall products, userId={}", userId);
            return fallbackFromMallProducts(scene, userId);
        }

        return generateRecommendation(query, scene, similarDocuments, userId);
    }

    /**
     * 刷新每日精选缓存
     */
    public void refreshDailyPicksCache() {
        log.info("定时任务：正在刷新每日精选缓存...");
        // 1. 调用LLM生成推荐结果
        RecommendationResponse response = recommendDailyPicks();
        
        // 2. 校验结果并写入Redis缓存
        List<ProductRecommendationItem> normalized = normalizeItems(response != null ? response.getItems() : null, "每日精选", null);
        if (!normalized.isEmpty()) {
            try {
                redisTemplate.opsForValue().set(DAILY_PICKS_CACHE_KEY, normalized);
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
        List<ProductRecommendationItem> normalized = normalizeItems(response != null ? response.getItems() : null, "个性化推荐", userId);
        if (!normalized.isEmpty()) {
            try {
                String cacheKey = PERSONALIZED_CACHE_PREFIX + userId;
                redisTemplate.opsForValue().set(cacheKey, normalized);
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
        RecommendationResponse response = recommend(request);
        if (response != null && response.getItems() != null && !response.getItems().isEmpty()) {
            return response;
        }
        log.info("Daily picks vector search empty, falling back to mall products");
        return fallbackFromMallProducts(request.getScene(), null);
    }

    private List<ProductRecommendationItem> normalizeItems(List<ProductRecommendationItem> rawItems, String scene, Long userId) {
        if (rawItems == null || rawItems.isEmpty()) {
            return List.of();
        }
        LinkedHashMap<String, ProductRecommendationItem> unique = new LinkedHashMap<>();
        for (ProductRecommendationItem raw : rawItems) {
            ProductRecommendationItem item = sanitizeItem(raw);
            if (item == null) {
                continue;
            }
            String productId = item.getProductId() != null ? item.getProductId().trim() : "";
            String title = item.getTitle() != null ? item.getTitle().trim() : "";
            String key = !productId.isEmpty() ? productId : title;
            if (key.isEmpty()) {
                continue;
            }
            ProductRecommendationItem existing = unique.get(key);
            if (existing == null) {
                unique.put(key, item);
                continue;
            }
            mergeItem(existing, item);
        }

        List<ProductRecommendationItem> result = new ArrayList<>(unique.values());
        enrichFromMallProducts(result, scene);
        if (result.size() >= DEFAULT_RECOMMENDATION_SIZE) {
            return result.subList(0, DEFAULT_RECOMMENDATION_SIZE);
        }

        RecommendationResponse fallback = fallbackFromMallProducts(scene, userId);
        List<ProductRecommendationItem> fb = fallback != null ? fallback.getItems() : null;
        if (fb != null) {
            for (ProductRecommendationItem it : fb) {
                if (result.size() >= DEFAULT_RECOMMENDATION_SIZE) {
                    break;
                }
                ProductRecommendationItem sanitized = sanitizeItem(it);
                if (sanitized == null) {
                    continue;
                }
                String id = sanitized.getProductId() != null ? sanitized.getProductId().trim() : "";
                if (id.isEmpty() || unique.containsKey(id)) {
                    continue;
                }
                unique.put(id, sanitized);
                result.add(sanitized);
            }
        }
        enrichFromMallProducts(result, scene);
        return result;
    }

    private boolean shouldRewriteCache(List<ProductRecommendationItem> cachedItems, List<ProductRecommendationItem> normalizedItems) {
        if (cachedItems == null || normalizedItems == null) {
            return false;
        }
        if (cachedItems.size() != normalizedItems.size()) {
            return true;
        }
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (ProductRecommendationItem item : cachedItems) {
            if (item == null) {
                return true;
            }
            String productId = item.getProductId() != null ? item.getProductId().trim() : "";
            if (!productId.isEmpty() && !seen.add(productId)) {
                return true;
            }
            String coverUrl = item.getCoverUrl();
            if (coverUrl != null && coverUrl.contains("`")) {
                return true;
            }
        }
        return false;
    }

    private ProductRecommendationItem sanitizeItem(ProductRecommendationItem item) {
        if (item == null) {
            return null;
        }
        if (item.getProductId() != null) {
            item.setProductId(item.getProductId().trim());
        }
        if (item.getTitle() != null) {
            item.setTitle(item.getTitle().trim());
        }
        if (item.getReason() != null) {
            item.setReason(item.getReason().trim());
        }
        if (item.getSpec() != null) {
            item.setSpec(item.getSpec().trim());
        }
        if (isPlaceholderSpec(item.getSpec())) {
            item.setSpec("");
        }
        if (item.getBrand() != null) {
            item.setBrand(item.getBrand().trim());
        }
        item.setCoverUrl(sanitizeUrl(item.getCoverUrl()));
        normalizeTitleAndBrand(item);
        return item;
    }

    private void enrichFromMallProducts(List<ProductRecommendationItem> items, String scene) {
        if (items == null || items.isEmpty()) {
            return;
        }
        List<Long> ids = items.stream()
                .map(ProductRecommendationItem::getProductId)
                .map(this::parseProductId)
                .filter(v -> v != null && v > 0)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return;
        }
        try {
            List<ProductDTO> products = mallProductClient.findByIds(ids);
            if (products == null || products.isEmpty()) {
                return;
            }
            Map<String, ProductDTO> byId = new HashMap<>();
            for (ProductDTO p : products) {
                if (p == null || p.getId() == null) {
                    continue;
                }
                byId.put(String.valueOf(p.getId()), p);
            }
            for (ProductRecommendationItem item : items) {
                if (item == null) {
                    continue;
                }
                ProductDTO p = byId.get(item.getProductId());
                if (p == null) {
                    continue;
                }
                ProductRecommendationItem authoritative = toRecommendationItem(p, scene);
                if (authoritative.getSpec() == null || authoritative.getSpec().isBlank() || isPlaceholderSpec(authoritative.getSpec())) {
                    String extracted = extractSpecFromDetail(p.getId());
                    if (extracted != null && !extracted.isBlank()) {
                        authoritative.setSpec(extracted);
                    }
                }
                mergeAuthoritative(item, authoritative);
                normalizeTitleAndBrand(item);
            }
        } catch (Exception e) {
            log.warn("rec.mall.enrich.failed, scene={}, productCount={}", scene, ids.size(), e);
        }
    }

    private Long parseProductId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim();
        if (!s.matches("\\d+")) {
            return null;
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void mergeAuthoritative(ProductRecommendationItem target, ProductRecommendationItem source) {
        if (target == null || source == null) {
            return;
        }
        if (shouldReplaceTitle(target, source)) {
            target.setTitle(source.getTitle());
        }
        if ((target.getBrand() == null || target.getBrand().isBlank()) && source.getBrand() != null && !source.getBrand().isBlank()) {
            target.setBrand(source.getBrand());
        }
        if (shouldReplaceSpec(target, source)) {
            target.setSpec(source.getSpec());
        }
        if ((target.getCoverUrl() == null || target.getCoverUrl().isBlank()) && source.getCoverUrl() != null && !source.getCoverUrl().isBlank()) {
            target.setCoverUrl(source.getCoverUrl());
        }
        if (isEmptyPrice(target.getPrice()) && !isEmptyPrice(source.getPrice())) {
            target.setPrice(source.getPrice());
        }
        if (target.getRemainQuantity() == null && source.getRemainQuantity() != null) {
            target.setRemainQuantity(source.getRemainQuantity());
        }
        if (source.getSaleCount() != null && source.getSaleCount() > 0) {
            target.setSaleCount(source.getSaleCount());
        }
        if (!target.isInStock() && source.isInStock()) {
            target.setInStock(true);
        }
    }

    private boolean shouldReplaceSpec(ProductRecommendationItem target, ProductRecommendationItem source) {
        String current = target != null ? target.getSpec() : null;
        String authoritative = source != null ? source.getSpec() : null;
        if (authoritative == null || authoritative.isBlank() || isPlaceholderSpec(authoritative)) {
            return false;
        }
        return current == null || current.isBlank() || isPlaceholderSpec(current);
    }

    private boolean isPlaceholderSpec(String spec) {
        if (spec == null) {
            return true;
        }
        String s = spec.trim();
        if (s.isEmpty()) {
            return true;
        }
        String k = normalizeKey(s);
        return k.contains(normalizeKey("未提供具体配置"))
                || k.contains(normalizeKey("暂无"))
                || k.contains(normalizeKey("但属主流笔记本品类"))
                || k.contains(normalizeKey("未知配置"));
    }

    private String extractSpecFromDetail(Long productId) {
        if (productId == null || productId <= 0) {
            return "";
        }
        try {
            ProductDetailDTO detail = mallProductClient.findDetailById(productId);
            String text = detail != null ? detail.getDetail() : null;
            if (text == null || text.isBlank()) {
                return "";
            }
            String cleaned = HTML_TAG_PATTERN.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();
            if (cleaned.isBlank()) {
                return "";
            }
            String cpu = extractCpu(cleaned);
            String ram = extractRam(cleaned);
            String storage = extractStorage(cleaned);
            if (cpu.isBlank() && ram.isBlank() && storage.isBlank()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            if (!cpu.isBlank()) {
                sb.append(cpu);
            }
            if (!ram.isBlank()) {
                if (!sb.isEmpty()) sb.append("/");
                sb.append(ram);
            }
            if (!storage.isBlank()) {
                if (!sb.isEmpty()) sb.append("/");
                sb.append(storage);
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("rec.mall.detail.spec.extract.failed, productId={}", productId, e);
            return "";
        }
    }

    private String extractCpu(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        Matcher m = CPU_PATTERN.matcher(text);
        if (!m.find()) {
            return "";
        }
        String g1 = m.group(1);
        String g2 = m.group(2);
        String cpu = g1 != null ? g1 : g2;
        cpu = cpu != null ? cpu.replaceAll("\\s+", "") : "";
        return cpu == null ? "" : cpu.trim();
    }

    private String extractRam(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        Matcher m = RAM_PATTERN.matcher(text);
        while (m.find()) {
            Integer gb = parsePositiveInt(m.group(1));
            if (gb != null && gb >= 4 && gb <= 64) {
                return gb + "G";
            }
        }
        return "";
    }

    private String extractStorage(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        Matcher t = SSD_TB_PATTERN.matcher(text);
        if (t.find()) {
            Integer tb = parsePositiveInt(t.group(1));
            if (tb != null && tb >= 1 && tb <= 4) {
                return tb + "T";
            }
        }
        Matcher g = SSD_GB_PATTERN.matcher(text);
        while (g.find()) {
            Integer gb = parsePositiveInt(g.group(1));
            if (gb != null && gb >= 128 && gb <= 2048) {
                return gb + "G";
            }
        }
        return "";
    }

    private Integer parsePositiveInt(String s) {
        if (s == null) {
            return null;
        }
        String v = s.trim();
        if (!v.matches("\\d+")) {
            return null;
        }
        try {
            int n = Integer.parseInt(v);
            return n > 0 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean shouldReplaceTitle(ProductRecommendationItem target, ProductRecommendationItem source) {
        String title = target != null && target.getTitle() != null ? target.getTitle().trim() : "";
        String brand = target != null && target.getBrand() != null ? target.getBrand().trim() : "";
        if (brand.isEmpty()) {
            brand = source != null && source.getBrand() != null ? source.getBrand().trim() : "";
        }
        String authoritativeTitle = source != null && source.getTitle() != null ? source.getTitle().trim() : "";
        if (authoritativeTitle.isEmpty()) {
            return false;
        }
        if (title.isEmpty()) {
            return true;
        }
        if (!brand.isEmpty()) {
            String normalizedTitle = normalizeKey(title);
            String normalizedBrand = normalizeKey(brand);
            if (!normalizedBrand.isEmpty() && normalizedTitle.endsWith(normalizedBrand) && !normalizeKey(authoritativeTitle).endsWith(normalizedBrand)) {
                return true;
            }
        }
        return false;
    }

    private boolean isEmptyPrice(BigDecimal price) {
        return price == null || price.compareTo(BigDecimal.ZERO) <= 0;
    }

    private void normalizeTitleAndBrand(ProductRecommendationItem item) {
        if (item == null) {
            return;
        }
        String title = item.getTitle() != null ? item.getTitle().trim() : "";
        String brand = item.getBrand() != null ? item.getBrand().trim() : "";
        if (title.isEmpty() || brand.isEmpty()) {
            return;
        }
        String t = normalizeKey(title);
        String b = normalizeKey(brand);
        if (!b.isEmpty() && t.contains(b)) {
            item.setBrand("");
        }
    }

    private String normalizeKey(String s) {
        if (s == null) {
            return "";
        }
        return s.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    private void mergeItem(ProductRecommendationItem target, ProductRecommendationItem source) {
        if (target == null || source == null) {
            return;
        }
        if ((target.getTitle() == null || target.getTitle().isBlank()) && source.getTitle() != null && !source.getTitle().isBlank()) {
            target.setTitle(source.getTitle());
        }
        if ((target.getReason() == null || target.getReason().isBlank()) && source.getReason() != null && !source.getReason().isBlank()) {
            target.setReason(source.getReason());
        }
        if ((target.getSpec() == null || target.getSpec().isBlank()) && source.getSpec() != null && !source.getSpec().isBlank()) {
            target.setSpec(source.getSpec());
        }
        if ((target.getBrand() == null || target.getBrand().isBlank()) && source.getBrand() != null && !source.getBrand().isBlank()) {
            target.setBrand(source.getBrand());
        }
        if ((target.getCoverUrl() == null || target.getCoverUrl().isBlank()) && source.getCoverUrl() != null && !source.getCoverUrl().isBlank()) {
            target.setCoverUrl(source.getCoverUrl());
        }
        if (target.getPrice() == null && source.getPrice() != null) {
            target.setPrice(source.getPrice());
        }
        if (target.getRemainQuantity() == null && source.getRemainQuantity() != null) {
            target.setRemainQuantity(source.getRemainQuantity());
        }
        if ((target.getSaleCount() == null || target.getSaleCount() == 0) && source.getSaleCount() != null && source.getSaleCount() > 0) {
            target.setSaleCount(source.getSaleCount());
        }
        if (!target.isInStock() && source.isInStock()) {
            target.setInStock(true);
        }
    }

    private String sanitizeUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) {
            return "";
        }
        s = stripWrapping(s, "`");
        s = stripWrapping(s, "\"");
        s = stripWrapping(s, "'");
        int open = s.indexOf('(');
        int close = open >= 0 ? s.indexOf(')', open + 1) : -1;
        if (open >= 0 && close > open) {
            String inside = s.substring(open + 1, close).trim();
            if (!inside.isEmpty()) {
                s = inside;
            }
        }
        s = s.replace("`", "").trim();
        return s;
    }

    private String stripWrapping(String s, String wrapper) {
        if (s == null || wrapper == null || wrapper.isEmpty()) {
            return s;
        }
        if (s.startsWith(wrapper) && s.endsWith(wrapper) && s.length() >= wrapper.length() * 2) {
            return s.substring(wrapper.length(), s.length() - wrapper.length()).trim();
        }
        return s;
    }

    private RecommendationResponse fallbackFromMallProducts(String scene, Long userId) {
        try {
            List<ProductDTO> products = fetchMallProducts(FALLBACK_PRODUCT_PAGE_SIZE);
            if (products.isEmpty()) {
                return new RecommendationResponse(new ArrayList<>());
            }

            int startOffset = 0;
            if (userId != null && userId > 0) {
                startOffset = Math.abs(userId.hashCode()) % Math.min(products.size(), 5);
            }

            List<ProductRecommendationItem> items = new ArrayList<>();
            for (int i = 0; i < products.size() && items.size() < DEFAULT_RECOMMENDATION_SIZE; i++) {
                ProductDTO p = products.get((startOffset + i) % products.size());
                ProductRecommendationItem item = toRecommendationItem(p, scene);
                if (item != null && item.getProductId() != null && !item.getProductId().trim().isEmpty()) {
                    items.add(item);
                }
            }
            return new RecommendationResponse(items);
        } catch (Exception e) {
            log.warn("Fallback mall products failed, scene={}, userId={}", scene, userId, e);
            return new RecommendationResponse(new ArrayList<>());
        }
    }

    private List<ProductDTO> fetchMallProducts(int pageSize) {
        ProductSearchConditionDTO condition = new ProductSearchConditionDTO();
        condition.setPageNo(1);
        condition.setPageSize(Math.max(1, pageSize));
        ResponsePageEntity<ProductDTO> response = mallProductClient.searchByPage(condition);
        List<ProductDTO> list = response != null ? response.getList() : null;
        return list != null ? list : List.of();
    }

    private ProductRecommendationItem toRecommendationItem(ProductDTO product, String scene) {
        if (product == null) {
            return null;
        }
        ProductRecommendationItem item = new ProductRecommendationItem();
        if (product.getId() != null) {
            item.setProductId(String.valueOf(product.getId()));
        }
        item.setTitle(product.getName());
        item.setBrand(product.getBrandName());
        item.setSpec(product.getModel());
        item.setPrice(product.getPrice());
        item.setSaleCount(product.getSaleCount());
        item.setRemainQuantity(product.getRemainQuantity());

        boolean inStock = isInStock(product);
        item.setInStock(inStock);
        item.setCoverUrl(resolveCoverUrl(product));
        item.setReason(buildFallbackReason(product, scene, inStock));
        return item;
    }

    private boolean isInStock(ProductDTO product) {
        if (product == null) {
            return false;
        }
        Integer remainQuantity = product.getRemainQuantity();
        if (remainQuantity != null) {
            return remainQuantity > 0;
        }
        Integer stock = product.getStock();
        if (stock != null) {
            return stock > 0;
        }
        Integer quantity = product.getQuantity();
        return quantity != null && quantity > 0;
    }

    private String resolveCoverUrl(ProductDTO product) {
        if (product == null) {
            return "";
        }
        String coverUrl = sanitizeUrl(product.getCoverUrl());
        if (!coverUrl.isEmpty()) {
            return coverUrl;
        }
        List<String> covers = product.getCover();
        if (covers != null) {
            for (String url : covers) {
                String candidate = sanitizeUrl(url);
                if (!candidate.isEmpty()) {
                    return candidate;
                }
            }
        }
        return "";
    }

    private String buildFallbackReason(ProductDTO product, String scene, boolean inStock) {
        StringBuilder sb = new StringBuilder();
        if (scene != null && !scene.isBlank()) {
            sb.append("【").append(scene.trim()).append("】");
        }
        String brand = product != null ? product.getBrandName() : null;
        if (brand != null && !brand.isBlank()) {
            sb.append(brand.trim()).append(" ");
        }
        Integer saleCount = product != null ? product.getSaleCount() : null;
        if (saleCount != null && saleCount > 0) {
            sb.append("近期热销 ").append(saleCount).append("+");
        } else {
            sb.append("近期热门");
        }
        sb.append("，");
        sb.append(inStock ? "库存充足" : "库存紧张");
        return sb.toString();
    }

    private RecommendationResponse generateRecommendation(String query, String scene, List<Document> documents, Long userId) {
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
                要求：
                1) 只能从“商品信息库”里选择商品，productId 必须严格使用库里的 ID
                2) 返回的 3 个商品 productId 必须互不相同（禁止重复推荐同一商品）
                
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

        List<ProductRecommendationItem> items = null;
        try {
            String raw = chatClient.prompt().user(prompt).call().content();
            items = parseRecommendationItems(raw);
        } catch (Exception e) {
            log.warn("recommendation.generate.parse_failed, scene={}, queryLen={}", scene, query != null ? query.length() : 0, e);
        }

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
        List<ProductRecommendationItem> normalized = normalizeGeneratedItems(items, documents, scene, userId);
        return new RecommendationResponse(normalized);
    }

    private List<ProductRecommendationItem> parseRecommendationItems(String raw) {
        String json = extractJsonArray(raw);
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return RECOMMENDATION_OBJECT_MAPPER.readValue(json, new TypeReference<List<ProductRecommendationItem>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private String extractJsonArray(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = stripCodeFence(raw).trim();
        int start = s.indexOf('[');
        if (start < 0) {
            return null;
        }
        int end = findMatchingBracketEnd(s, start);
        if (end < 0) {
            return null;
        }
        return s.substring(start, end + 1).trim();
    }

    private String stripCodeFence(String raw) {
        String s = raw;
        int fenceStart = s.indexOf("```");
        if (fenceStart < 0) {
            return s;
        }
        int fenceEnd = s.indexOf("```", fenceStart + 3);
        if (fenceEnd < 0) {
            return s;
        }
        String inside = s.substring(fenceStart + 3, fenceEnd);
        int firstNewline = inside.indexOf('\n');
        if (firstNewline >= 0) {
            String header = inside.substring(0, firstNewline).trim().toLowerCase();
            if (header.equals("json") || header.equals("jsonc") || header.equals("javascript")) {
                return inside.substring(firstNewline + 1);
            }
        }
        return inside;
    }

    private int findMatchingBracketEnd(String s, int startIndex) {
        int depth = 0;
        boolean inString = false;
        boolean escape = false;
        for (int i = startIndex; i < s.length(); i++) {
            char c = s.charAt(i);
            if (escape) {
                escape = false;
                continue;
            }
            if (c == '\\') {
                if (inString) {
                    escape = true;
                }
                continue;
            }
            if (c == '"') {
                inString = !inString;
                continue;
            }
            if (inString) {
                continue;
            }
            if (c == '[') {
                depth++;
                continue;
            }
            if (c == ']') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private List<ProductRecommendationItem> normalizeGeneratedItems(List<ProductRecommendationItem> rawItems, List<Document> documents, String scene, Long userId) {
        LinkedHashMap<String, ProductRecommendationItem> unique = new LinkedHashMap<>();
        if (rawItems != null) {
            for (ProductRecommendationItem raw : rawItems) {
                ProductRecommendationItem item = sanitizeItem(raw);
                if (item == null) {
                    continue;
                }
                String productId = item.getProductId() != null ? item.getProductId().trim() : "";
                String title = item.getTitle() != null ? item.getTitle().trim() : "";
                String key = !productId.isEmpty() ? productId : title;
                if (key.isEmpty()) {
                    continue;
                }
                ProductRecommendationItem existing = unique.get(key);
                if (existing == null) {
                    unique.put(key, item);
                } else {
                    mergeItem(existing, item);
                }
                if (unique.size() >= DEFAULT_RECOMMENDATION_SIZE) {
                    break;
                }
            }
        }

        List<ProductRecommendationItem> result = new ArrayList<>(unique.values());
        if (result.size() < DEFAULT_RECOMMENDATION_SIZE && documents != null) {
            for (Document doc : documents) {
                if (result.size() >= DEFAULT_RECOMMENDATION_SIZE) {
                    break;
                }
                ProductRecommendationItem fromDoc = buildItemFromDocument(doc, scene);
                fromDoc = sanitizeItem(fromDoc);
                if (fromDoc == null) {
                    continue;
                }
                String id = fromDoc.getProductId() != null ? fromDoc.getProductId().trim() : "";
                String title = fromDoc.getTitle() != null ? fromDoc.getTitle().trim() : "";
                String key = !id.isEmpty() ? id : title;
                if (key.isEmpty() || unique.containsKey(key)) {
                    continue;
                }
                unique.put(key, fromDoc);
                result.add(fromDoc);
            }
        }

        if (result.size() < DEFAULT_RECOMMENDATION_SIZE) {
            RecommendationResponse fallback = fallbackFromMallProducts(scene, userId);
            List<ProductRecommendationItem> fb = fallback != null ? fallback.getItems() : null;
            if (fb != null) {
                for (ProductRecommendationItem it : fb) {
                    if (result.size() >= DEFAULT_RECOMMENDATION_SIZE) {
                        break;
                    }
                    ProductRecommendationItem sanitized = sanitizeItem(it);
                    if (sanitized == null) {
                        continue;
                    }
                    String id = sanitized.getProductId() != null ? sanitized.getProductId().trim() : "";
                    if (id.isEmpty() || unique.containsKey(id)) {
                        continue;
                    }
                    unique.put(id, sanitized);
                    result.add(sanitized);
                }
            }
        }

        enrichFromMallProducts(result, scene);
        return result.size() <= DEFAULT_RECOMMENDATION_SIZE ? result : result.subList(0, DEFAULT_RECOMMENDATION_SIZE);
    }

    private ProductRecommendationItem buildItemFromDocument(Document doc, String scene) {
        if (doc == null) {
            return null;
        }
        Object idObj = doc.getMetadata() != null ? doc.getMetadata().get("id") : null;
        String id = idObj != null ? idObj.toString().trim() : "";
        if (id.isEmpty()) {
            return null;
        }

        ProductRecommendationItem item = new ProductRecommendationItem();
        item.setProductId(id);
        String title = findMetadataString(doc, "name", "title", "productName");
        if (title == null || title.isBlank()) {
            String text = doc.getText();
            if (text != null && !text.isBlank()) {
                String trimmed = text.trim();
                item.setTitle(trimmed.length() > 60 ? trimmed.substring(0, 60) : trimmed);
            }
        } else {
            item.setTitle(title.trim());
        }

        String brand = findMetadataString(doc, "brand");
        if (brand != null && !brand.isBlank()) {
            item.setBrand(brand.trim());
        }
        String spec = findMetadataString(doc, "spec", "model");
        if (spec == null || spec.isBlank()) {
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
        if (spec != null && !spec.isBlank()) {
            item.setSpec(spec.trim());
        }

        String coverUrl = findMetadataString(doc, "coverUrl");
        if (coverUrl != null && !coverUrl.isBlank()) {
            item.setCoverUrl(coverUrl);
        }

        Object priceObj = doc.getMetadata() != null ? doc.getMetadata().get("price") : null;
        if (priceObj instanceof Number) {
            item.setPrice(BigDecimal.valueOf(((Number) priceObj).doubleValue()));
        }
        Object remainQuantityObj = doc.getMetadata() != null ? doc.getMetadata().get("remainQuantity") : null;
        if (remainQuantityObj instanceof Number) {
            int remain = ((Number) remainQuantityObj).intValue();
            item.setRemainQuantity(remain);
            item.setInStock(remain > 0);
        }
        Object saleCountObj = doc.getMetadata() != null ? doc.getMetadata().get("saleCount") : null;
        if (saleCountObj instanceof Number) {
            item.setSaleCount(((Number) saleCountObj).intValue());
        }
        if (item.getReason() == null || item.getReason().isBlank()) {
            StringBuilder sb = new StringBuilder();
            if (scene != null && !scene.isBlank()) {
                sb.append("【").append(scene.trim()).append("】");
            }
            sb.append("基于商品信息库候选补齐");
            item.setReason(sb.toString());
        }
        return item;
    }

    private String findMetadataString(Document doc, String... keys) {
        if (doc == null || doc.getMetadata() == null || keys == null) {
            return null;
        }
        for (String k : keys) {
            if (k == null || k.isBlank()) {
                continue;
            }
            Object v = doc.getMetadata().get(k);
            if (v != null) {
                String s = v.toString();
                if (s != null && !s.trim().isEmpty()) {
                    return s;
                }
            }
        }
        return null;
    }
}
