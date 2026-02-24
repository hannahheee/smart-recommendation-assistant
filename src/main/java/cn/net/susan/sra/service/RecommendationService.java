package cn.net.susan.sra.service;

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

    /**
     * 执行商品推荐流程
     * 1. 语义检索：从向量数据库查找相关商品
     * 2. 上下文构建：组装Prompt
     * 3. 结构化生成：要求LLM返回JSON格式推荐列表
     *
     * @param request 推荐请求（包含场景、查询词）
     * @return 结构化的商品推荐列表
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

        // 2. 构建LLM上下文
        String context = similarDocuments.stream()
                .map(Document::getText)
                .collect(Collectors.joining("\n\n"));

        // 3. 构建Prompt，要求返回JSON格式
        String prompt = String.format("""
                你是一个智能购物助手。请根据以下商品信息和用户请求，推荐最合适的3个商品。
                
                用户请求: %s
                使用场景: %s
                
                商品信息库:
                %s
                
                请严格按照以下JSON数组格式返回结果，不要包含Markdown标记：
                [
                    {
                        "productId": "商品ID (优先从元数据获取，否则使用名称)",
                        "title": "商品名称",
                        "reason": "推荐理由 (解释为什么该商品适合用户需求)",
                        "price": 价格数值,
                        "inStock": true/false (根据库存情况判断)
                    }
                ]
                """, query, scene, context);

        ChatClient chatClient = chatClientBuilder.build();
        
        // 调用LLM并解析为对象列表
        List<ProductRecommendationItem> items = chatClient.prompt()
                .user(prompt)
                .call()
                .entity(new ParameterizedTypeReference<List<ProductRecommendationItem>>() {});

        return new RecommendationResponse(items);
    }
}
