package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatSession;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.env.Environment;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class RagServiceTest {

    @Test
    void buildChatSearchRequest_shouldIncludeBudgetHintAndUseSceneScopedConfig_whenProvided() {
        VectorStore vectorStore = Mockito.mock(VectorStore.class);
        Environment environment = Mockito.mock(Environment.class);
        when(environment.getProperty("sra.ai.rag.chat.top-k")).thenReturn("9");
        when(environment.getProperty("sra.ai.rag.chat.similarity-threshold")).thenReturn("0.55");
        when(environment.getProperty("sra.ai.rag.chat.query-suffix")).thenReturn("商品 评测");

        RagService service = new RagService(vectorStore, environment);

        ChatSession session = new ChatSession();
        session.setBudgetMinYuan(1000);
        session.setBudgetMaxYuan(2000);

        SearchRequest req = service.buildChatSearchRequest("推荐一款笔记本", session, "chat");

        assertEquals(9, req.getTopK());
        assertEquals(0.55, req.getSimilarityThreshold());
        assertTrue(req.getQuery().contains("推荐一款笔记本"));
        assertTrue(req.getQuery().contains("商品 评测"));
        assertTrue(req.getQuery().contains("预算 1000-2000 元"));
    }

    @Test
    void buildChatSearchRequest_shouldFallbackToDefaults_whenConfigMissing() {
        VectorStore vectorStore = Mockito.mock(VectorStore.class);
        Environment environment = Mockito.mock(Environment.class);
        RagService service = new RagService(vectorStore, environment);

        SearchRequest req = service.buildChatSearchRequest("键盘", null, null);

        assertEquals(6, req.getTopK());
        assertTrue(req.getSimilarityThreshold() <= 0);
        assertTrue(req.getQuery().contains("键盘"));
    }

    @Test
    void should_build_prompt_context_when_retrieved_documents_exist() {
        VectorStore vectorStore = Mockito.mock(VectorStore.class);
        Environment environment = Mockito.mock(Environment.class);
        when(environment.getProperty("sra.ai.rag.prompt-context-top-k")).thenReturn("2");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                new Document("d1", "第一段 商品有货，支持7天退货", Map.of()),
                new Document("d2", "第二段 价格 599 元", Map.of()),
                new Document("d3", "第三段 额外信息", Map.of())
        ));
        RagService service = new RagService(vectorStore, environment);

        String context = service.buildPromptContext("这个键盘怎么样", null, "chat");

        assertTrue(context.contains("片段1"));
        assertTrue(context.contains("片段2"));
        assertTrue(!context.contains("片段3"));
    }
}
