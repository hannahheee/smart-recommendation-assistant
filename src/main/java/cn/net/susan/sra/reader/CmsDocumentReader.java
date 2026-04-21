package cn.net.susan.sra.reader;

import cn.net.susan.sra.client.api.MallProductClient;
import cn.net.susan.sra.client.dto.ProductDTO;
import cn.net.susan.sra.client.dto.ProductDetailDTO;
import cn.net.susan.sra.client.dto.ProductSearchConditionDTO;
import cn.net.susan.sra.client.dto.ProductSearchResultDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import cn.net.susan.sra.config.RagProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

/**
 * CMS 文档读取器。
 *
 * <p>负责从商品中心读取详情与评价摘要，并从帮助文档目录加载 FAQ/政策文档，
 * 统一产出可向量化的 {@link Document} 列表。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CmsDocumentReader {

    private final MallProductClient mallProductClient;
    private final ResourcePatternResolver resourcePatternResolver;
    private final RagProperties ragProperties;

    /**
     * 读取单个商品的 CMS 文档（商品详情 + 用户评价摘要）。
     *
     * @param product 商品基本信息
     * @return 文档列表
     */
    public List<Document> readProductDocuments(ProductDTO product) {
        List<Document> documents = new ArrayList<>();
        if (product == null || product.getId() == null) {
            return documents;
        }
        appendProductDetailDocument(documents, product);
        appendReviewSummaryDocument(documents, product);
        return documents;
    }

    /**
     * 读取帮助文档（例如售后政策、FAQ）。
     *
     * @return 文档列表
     */
    public List<Document> readHelpDocuments() {
        List<Document> documents = new ArrayList<>();
        List<String> patterns = resolveHelpDocPatterns();
        for (String pattern : patterns) {
            try {
                Resource[] resources = resolveResources(pattern);
                for (Resource resource : resources) {
                    if (resource == null || !resource.exists() || !resource.isReadable()) {
                        continue;
                    }
                    String text = readResourceText(resource);
                    if (text.isBlank()) {
                        continue;
                    }
                    documents.add(new Document(
                            stableUuid("help-doc:" + safe(resource.getFilename())),
                            text,
                            buildHelpMetadata(resource)
                    ));
                }
            } catch (Exception e) {
                log.warn("cms.reader.help.failed, pattern={}", pattern, e);
            }
        }
        return documents;
    }

    private void appendProductDetailDocument(List<Document> documents, ProductDTO product) {
        try {
            ProductDetailDTO detail = mallProductClient.findDetailById(product.getId());
            String detailText = detail != null ? sanitize(detail.getDetail()) : "";
            if (detailText.isBlank()) {
                return;
            }
            String content = "商品详情页\n"
                    + "商品名称: " + safe(product.getName()) + "\n"
                    + "品牌: " + safe(product.getBrandName()) + "\n"
                    + "分类: " + safe(product.getCategoryName()) + "\n"
                    + "详情: " + detailText;
            documents.add(new Document(
                    stableUuid("product-detail:" + product.getId()),
                    content,
                    buildProductMetadata(product, "PRODUCT_DETAIL")
            ));
        } catch (Exception e) {
            log.warn("cms.reader.product.detail.failed, productId={}", product.getId(), e);
        }
    }

    private void appendReviewSummaryDocument(List<Document> documents, ProductDTO product) {
        ProductSearchResultDTO review = fetchReviewSummary(product);
        String positiveRating = review != null ? safe(review.getPositiveRating()) : "";
        String commentCount = review != null ? safe(review.getCommentCount()) : "";
        if (positiveRating.isBlank() && commentCount.isBlank()) {
            return;
        }
        String content = "用户评价摘要\n"
                + "商品名称: " + safe(product.getName()) + "\n"
                + "评价总数: " + (commentCount.isBlank() ? "未知" : commentCount) + "\n"
                + "好评率: " + (positiveRating.isBlank() ? "未知" : positiveRating) + "\n"
                + "销量: " + safe(product.getSaleCount());
        documents.add(new Document(
                stableUuid("product-review-summary:" + product.getId()),
                content,
                buildProductMetadata(product, "PRODUCT_REVIEW_SUMMARY")
        ));
    }

    private ProductSearchResultDTO fetchReviewSummary(ProductDTO product) {
        if (product == null || product.getName() == null || product.getName().isBlank()) {
            return null;
        }
        try {
            ProductSearchConditionDTO condition = new ProductSearchConditionDTO();
            condition.setKeyword(product.getName().trim());
            condition.setPageNo(1);
            condition.setPageSize(1);
            ResponsePageEntity<ProductSearchResultDTO> response = mallProductClient.searchFromES(condition);
            if (response == null || response.getList() == null || response.getList().isEmpty()) {
                return null;
            }
            return response.getList().get(0);
        } catch (Exception e) {
            log.warn("cms.reader.review.summary.failed, productId={}", product.getId(), e);
            return null;
        }
    }

    private List<String> resolveHelpDocPatterns() {
        if (ragProperties == null || ragProperties.getCms() == null || ragProperties.getCms().getHelpDocs() == null) {
            return List.of();
        }
        List<String> patterns = ragProperties.getCms().getHelpDocs().getPatterns();
        return patterns != null ? patterns : List.of();
    }

    private Resource[] resolveResources(String pattern) {
        if (pattern == null || pattern.isBlank()) {
            return new Resource[0];
        }
        try {
            return resourcePatternResolver.getResources(normalizePattern(pattern));
        } catch (Exception e) {
            log.warn("cms.reader.help.pattern.failed, pattern={}", pattern, e);
            return new Resource[0];
        }
    }

    private String normalizePattern(String pattern) {
        String p = pattern != null ? pattern.trim() : "";
        if (p.isEmpty()) {
            return p;
        }
        if (p.endsWith("/")) {
            return p + "**/*.md";
        }
        if (!p.contains("*") && !p.toLowerCase().endsWith(".md")) {
            return p + "/**/*.md";
        }
        return p;
    }

    private String readResourceText(Resource resource) {
        try {
            String text = StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
            return sanitize(text);
        } catch (IOException e) {
            log.warn("cms.reader.help.read.failed, resource={}", resource, e);
            return "";
        }
    }

    private Map<String, Object> buildProductMetadata(ProductDTO product, String sourceType) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("sourceType", sourceType);
        metadata.put("source", "CMS");
        metadata.put("id", product.getId() != null ? product.getId() : 0L);
        metadata.put("name", safe(product.getName()));
        metadata.put("brand", safe(product.getBrandName()));
        metadata.put("category", safe(product.getCategoryName()));
        metadata.put("price", product.getPrice() != null ? product.getPrice() : 0);
        metadata.put("model", safe(product.getModel()));
        metadata.put("spec", safe(product.getModel()));
        metadata.put("remainQuantity", product.getRemainQuantity() != null ? product.getRemainQuantity() : 0);
        metadata.put("saleCount", product.getSaleCount() != null ? product.getSaleCount() : 0);
        metadata.put("coverUrl", safe(product.getCoverUrl()));
        return metadata;
    }

    private Map<String, Object> buildHelpMetadata(Resource resource) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("sourceType", "HELP_DOC");
        metadata.put("source", "CMS");
        metadata.put("name", safe(resource.getFilename()));
        metadata.put("path", safe(resource.getDescription()));
        return metadata;
    }

    private String sanitize(String value) {
        if (value == null) {
            return "";
        }
        String noHtml = value.replaceAll("(?is)<[^>]+>", " ");
        return noHtml.replaceAll("\\s+", " ").trim();
    }

    private String safe(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private String stableUuid(String seed) {
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
