package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatSession;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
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
    private static final double DEFAULT_CHAT_SIMILARITY_THRESHOLD = -1;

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

    public boolean isQualityIssueSupport7DaysReturn(String userMessage) {
        String query = buildRagQuery(userMessage, "电子产品 退换货政策 质量问题 7天");
        List<Document> policyDocs = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(3).build());
        for (Document d : policyDocs) {
            String text = d != null && d.getText() != null ? d.getText() : "";
            if (text.contains("质量问题") && (text.contains("7天") || text.contains("七天"))) {
                return true;
            }
        }
        return false;
    }

    public String generateReviewDraft(String userMessage) {
        String query = buildRagQuery(userMessage, "商品特性 材质 评价要点");
        List<Document> docs = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(3).build());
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
        return builder.build();
    }

    private List<String> retrieveTopProductNames(
            String userMessage,
            int topK,
            List<String> fallbackNames,
            String... queries
    ) {
        List<Document> all = new ArrayList<>();
        if (queries != null) {
            for (String q : queries) {
                if (q == null || q.isBlank()) {
                    continue;
                }
                all.addAll(vectorStore.similaritySearch(SearchRequest.builder().query(q).topK(topK).build()));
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
