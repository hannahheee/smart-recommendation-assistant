package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatSession;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

/**
 * RAG 领域服务。
 *
 * <p>该类聚焦“检索相关”的领域能力，负责：
 * 1) 依据用户问题和会话预算信息构造检索请求；
 * 2) 从向量库召回商品/政策知识片段；
 * 3) 将检索结果整理为可直接注入 Prompt 的上下文文本。
 *
 * <p>该服务不承担模型调用职责，只输出检索参数或检索结果，供上层 Agent 编排使用。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RagService {

    private static final List<String> DEFAULT_KEYBOARD_TOP5 = List.of(
            "Keychron K2",
            "NuPhy Air75",
            "Logitech MX Mechanical",
            "Leopold FC750R",
            "Ducky One 2"
    );

    private final VectorStore vectorStore;
    private final Environment environment;

    private static final String DEFAULT_CHAT_QUERY_SUFFIX = "商品 价格 规格 库存";
    private static final int DEFAULT_CHAT_TOP_K = 6;
    private static final int DEFAULT_CHAT_CONTEXT_TOP_K = 5;
    private static final double DEFAULT_CHAT_SIMILARITY_THRESHOLD = -1;
    private static final int DEBUG_QUERY_PREVIEW_LEN = 200;

    /**
     * 面向“程序员键盘”场景执行多路召回，输出 Top5 商品名称。
     *
     * @param userMessage 用户原始问题
     * @return 商品名称列表（最多 5 条，若召回不足会使用兜底列表补齐）
     */
    public List<String> retrieveTop5ProductsForKeyboardQuery(String userMessage) {
        List<String> items = retrieveTopProductNames(
                userMessage,
                5,
                DEFAULT_KEYBOARD_TOP5,
                buildRagQuery(userMessage, "商品描述 评测"),
                buildRagQuery(userMessage, containsBudgetHint(userMessage) ? "预算 推荐" : "性价比 推荐")
        );
        return items;
    }

    /**
     * 基于政策知识检索判断“质量问题是否支持 7 天退货”。
     *
     * @param userMessage 用户问题
     * @return true 表示在召回片段中匹配到支持规则；false 表示未命中
     */
    public boolean isQualityIssueSupport7DaysReturn(String userMessage) {
        String query = buildRagQuery(userMessage, "电子产品 退换货政策 质量问题 7天");
        List<Document> policyDocs;
        try {
            policyDocs = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(3).build());
        } catch (Exception ex) {
            log.warn("rag.vector.search_failed, topK={}, queryLen={}, queryPreview={}",
                    3, query.length(), preview(query, DEBUG_QUERY_PREVIEW_LEN), ex);
            return false;
        }
        for (Document d : policyDocs) {
            String text = d != null && d.getText() != null ? d.getText() : "";
            if (text.contains("质量问题") && (text.contains("7天") || text.contains("七天"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 基于商品知识片段生成评价草稿。
     *
     * @param userMessage 用户问题
     * @return 评价草稿文本
     */
    public String generateReviewDraft(String userMessage) {
        String query = buildRagQuery(userMessage, "商品特性 材质 评价要点");
        List<Document> docs;
        try {
            docs = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(3).build());
        } catch (Exception ex) {
            log.warn("rag.vector.search_failed, topK={}, queryLen={}, queryPreview={}",
                    3, query.length(), preview(query, DEBUG_QUERY_PREVIEW_LEN), ex);
            docs = List.of();
        }
        return buildReviewDraft(userMessage, docs);
    }

    /**
     * 构建对话场景下的 RAG 检索参数。
     *
     * @param userMessage 用户输入
     * @param session     会话上下文（可为空）
     * @param scene       场景（可为空，默认 chat）
     * @return SearchRequest
     */
    public SearchRequest buildChatSearchRequest(String userMessage, ChatSession session, String scene) {
        String s = scene != null ? scene.trim().toLowerCase() : "";
        if (s.isBlank()) {
            s = "chat";
        }
        int topK = parseInt(environment.getProperty("sra.ai.rag." + s + ".top-k"), DEFAULT_CHAT_TOP_K);
        double threshold = parseDouble(environment.getProperty("sra.ai.rag." + s + ".similarity-threshold"), DEFAULT_CHAT_SIMILARITY_THRESHOLD);
        String suffix = environment.getProperty("sra.ai.rag." + s + ".query-suffix");
        if (suffix == null || suffix.isBlank()) {
            suffix = DEFAULT_CHAT_QUERY_SUFFIX;
        }
        String budgetHint = buildBudgetHint(session);
        String query = buildRagQuery(userMessage, suffix + (budgetHint.isBlank() ? "" : (" " + budgetHint)));

        SearchRequest.Builder builder = SearchRequest.builder().query(query).topK(Math.max(1, topK));
        if (threshold <= 0) {
            builder = builder.similarityThresholdAll();
        } else {
            builder = builder.similarityThreshold(threshold);
        }
        SearchRequest request = builder.build();
        if (isRagDebugEnabled()) {
            log.info("rag.search.request scene={}, topK={}, threshold={}, queryPreview={}",
                    s,
                    Math.max(1, topK),
                    threshold,
                    preview(query, DEBUG_QUERY_PREVIEW_LEN));
        }
        return request;
    }

    /**
     * 基于当前问题检索文档并构建可直接注入 Prompt 的上下文片段。
     *
     * @param userMessage 用户输入
     * @param session     会话上下文（可为空）
     * @param scene       场景（可为空，默认 chat）
     * @return 上下文片段文本
     */
    public String buildPromptContext(String userMessage, ChatSession session, String scene) {
        SearchRequest request = buildChatSearchRequest(userMessage, session, scene);
        List<Document> docs;
        try {
            docs = vectorStore.similaritySearch(request);
        } catch (Exception ex) {
            String q = request != null ? request.getQuery() : "";
            log.warn("rag.vector.search_failed, topK={}, queryLen={}, queryPreview={}",
                    request != null ? request.getTopK() : null,
                    q != null ? q.length() : null,
                    preview(q, DEBUG_QUERY_PREVIEW_LEN),
                    ex);
            docs = List.of();
        }
        if (docs == null || docs.isEmpty()) {
            if (isRagDebugEnabled()) {
                log.info("rag.search.empty scene={}, topK={}", scene != null ? scene.trim() : "chat", request != null ? request.getTopK() : null);
            }
            return "";
        }
        int contextTopK = parseInt(
                environment.getProperty("sra.ai.rag.prompt-context-top-k"),
                DEFAULT_CHAT_CONTEXT_TOP_K
        );
        if (isRagDebugEnabled()) {
            log.info("rag.search.hit scene={}, retrieved={}, promptContextTopK={}",
                    scene != null ? scene.trim() : "chat",
                    docs.size(),
                    Math.max(1, contextTopK));
        }
        int limit = Math.max(1, contextTopK);
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (Document d : docs) {
            if (d == null || d.getText() == null || d.getText().isBlank()) {
                continue;
            }
            sb.append("片段").append(count + 1).append(": ").append(compactText(d.getText())).append("\n");
            count++;
            if (count >= limit) {
                break;
            }
        }
        return sb.toString().trim();
    }

    private boolean isRagDebugEnabled() {
        try {
            String raw = environment.getProperty("sra.ai.rag.debug");
            return raw != null && ("true".equalsIgnoreCase(raw.trim()) || "1".equals(raw.trim()));
        } catch (Exception e) {
            return false;
        }
    }

    private String preview(String s, int maxLen) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("\\s+", " ").trim();
        if (t.length() <= maxLen) {
            return t;
        }
        return t.substring(0, Math.max(0, maxLen)) + "...";
    }

    private List<String> retrieveTopProductNames(
            String userMessage,
            int topK,
            List<String> fallbackNames,
            String... queries
    ) {
        // 多查询合并召回：提高同义问法和弱表达下的命中率。
        List<Document> all = new ArrayList<>();
        if (queries != null) {
            for (String q : queries) {
                if (q == null || q.isBlank()) {
                    continue;
                }
                try {
                    all.addAll(vectorStore.similaritySearch(SearchRequest.builder().query(q).topK(topK).build()));
                } catch (Exception ex) {
                    log.warn("rag.vector.search_failed, topK={}, queryLen={}, queryPreview={}",
                            topK, q.length(), preview(q, DEBUG_QUERY_PREVIEW_LEN), ex);
                }
            }
        }

        List<String> items = new ArrayList<>();
        for (Document d : all) {
            String name = resolveNameFromDocument(d);
            if (name != null && !name.isEmpty() && !items.contains(name)) {
                items.add(name);
            }
            if (items.size() >= topK) {
                break;
            }
        }

        if (fallbackNames != null) {
            for (String n : fallbackNames) {
                if (items.size() >= topK) {
                    break;
                }
                if (n != null && !n.isBlank() && !items.contains(n)) {
                    items.add(n);
                }
            }
        }
        return items;
    }

    private String resolveNameFromDocument(Document d) {
        if (d == null) {
            return null;
        }
        Object nameObj = d.getMetadata() != null ? d.getMetadata().get("name") : null;
        if (nameObj != null && !String.valueOf(nameObj).trim().isEmpty()) {
            return String.valueOf(nameObj).trim();
        }
        Object titleObj = d.getMetadata() != null ? d.getMetadata().get("title") : null;
        if (titleObj != null && !String.valueOf(titleObj).trim().isEmpty()) {
            return String.valueOf(titleObj).trim();
        }
        return null;
    }

    private String buildRagQuery(String message, String suffix) {
        String base = message == null ? "" : message.trim();
        if (base.isEmpty()) {
            return suffix == null ? "" : suffix.trim();
        }
        String s = suffix == null ? "" : suffix.trim();
        if (s.isEmpty()) {
            return base;
        }
        return base + " " + s;
    }

    private boolean containsBudgetHint(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        return s.contains("预算") || s.contains("元") || s.contains("￥") || s.contains("价格");
    }

    private String buildReviewDraft(String message, List<Document> docs) {
        String msg = message == null ? "" : message.trim();
        String keyword = msg.contains("舒服") ? "舒适" : "满意";
        boolean hasSoft = containsAny(docs, "亲肤", "柔软");
        boolean hasStretch = containsAny(docs, "高弹", "弹性");
        boolean hasBreath = containsAny(docs, "透气", "排汗");
        boolean hasNoBind = msg.contains("束缚") || containsAny(docs, "无束缚", "不紧绷");
        StringBuilder sb = new StringBuilder();
        sb.append("穿着很").append(keyword).append("，");
        if (hasSoft) {
            sb.append("面料亲肤，");
        }
        if (hasBreath) {
            sb.append("透气不闷，");
        }
        if (hasStretch) {
            sb.append("弹性很好，");
        }
        if (hasNoBind) {
            sb.append("活动时没有束缚感，");
        }
        sb.append("整体很推荐！");
        String content = sb.toString().replaceAll("，+", "，");
        return content.length() > 50 ? content.substring(0, 50) : content;
    }

    private boolean containsAny(List<Document> docs, String... keywords) {
        if (docs == null || docs.isEmpty() || keywords == null || keywords.length == 0) {
            return false;
        }
        for (Document d : docs) {
            String text = d != null && d.getText() != null ? d.getText() : "";
            if (text.isEmpty()) {
                continue;
            }
            for (String k : keywords) {
                if (k != null && !k.isBlank() && text.contains(k)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String compactText(String text) {
        if (text == null) {
            return "";
        }
        String compact = text.replaceAll("\\s+", " ").trim();
        if (compact.length() <= 500) {
            return compact;
        }
        return compact.substring(0, 500) + "...";
    }

    private String buildBudgetHint(ChatSession session) {
        Integer min = session != null ? session.getBudgetMinYuan() : null;
        Integer max = session != null ? session.getBudgetMaxYuan() : null;
        if (min == null && max == null) {
            return "";
        }
        if (min != null && max != null) {
            return "预算 " + min + "-" + max + " 元";
        }
        if (max != null) {
            return "预算不超过 " + max + " 元";
        }
        return "预算不少于 " + min + " 元";
    }

    private int parseInt(String raw, int defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private double parseDouble(String raw, double defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
