package cn.net.susan.sra.service;

import cn.net.susan.sra.memory.ChatHistoryEntryDocument;
import cn.net.susan.sra.memory.ChatHistoryEntryRepository;
import cn.net.susan.sra.domain.ChatHistoryAppendRequest;
import cn.net.susan.sra.domain.ChatHistoryPageResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
/**
 * 业务服务：ChatHistoryServiceTest
 */

class ChatHistoryServiceTest {

    @Test
    void getHistory_shouldDedupeAdjacentEntries_whenSameRoleKindTextAndPayload() {
        ChatHistoryEntryRepository repository = mock(ChatHistoryEntryRepository.class);
        ChatHistoryService service = new ChatHistoryService(new ObjectMapper(), repository);

        ChatHistoryEntryDocument d1 = new ChatHistoryEntryDocument();
        d1.setId("1");
        d1.setSessionId("sid-1");
        d1.setRole("ai");
        d1.setKind("text");
        d1.setText("继续推荐商品");
        d1.setPayload(Map.of());
        d1.setCreatedAt(Instant.parse("2026-03-22T00:00:00Z"));

        ChatHistoryEntryDocument d2 = new ChatHistoryEntryDocument();
        d2.setId("2");
        d2.setSessionId("sid-1");
        d2.setRole("ai");
        d2.setKind("text");
        d2.setText("继续推荐商品");
        d2.setPayload(Map.of());
        d2.setCreatedAt(Instant.parse("2026-03-22T00:00:01Z"));

        ChatHistoryEntryDocument d3 = new ChatHistoryEntryDocument();
        d3.setId("3");
        d3.setSessionId("sid-1");
        d3.setRole("ai");
        d3.setKind("text");
        d3.setText("好的，我再推荐几款。");
        d3.setPayload(Map.of());
        d3.setCreatedAt(Instant.parse("2026-03-22T00:00:02Z"));

        when(repository.findBySessionIdOrderByCreatedAtAsc("sid-1")).thenReturn(List.of(d1, d2, d3));

        assertEquals(2, service.getHistory("sid-1").getEntries().size());
        assertEquals("继续推荐商品", service.getHistory("sid-1").getEntries().get(0).getText());
        assertEquals("好的，我再推荐几款。", service.getHistory("sid-1").getEntries().get(1).getText());
    }

    @Test
    void getHistory_shouldDedupeRepeatedTurnBlocks_whenAiTextAndProductsDuplicated() {
        ChatHistoryEntryRepository repository = mock(ChatHistoryEntryRepository.class);
        ChatHistoryService service = new ChatHistoryService(new ObjectMapper(), repository);

        ChatHistoryEntryDocument t1 = new ChatHistoryEntryDocument();
        t1.setId("t1");
        t1.setSessionId("sid-1");
        t1.setRole("ai");
        t1.setKind("text");
        t1.setText("我为你推荐以下几款");
        t1.setPayload(Map.of());
        t1.setCreatedAt(Instant.parse("2026-03-22T00:00:00Z"));

        ChatHistoryEntryDocument p1 = new ChatHistoryEntryDocument();
        p1.setId("p1");
        p1.setSessionId("sid-1");
        p1.setRole("ai");
        p1.setKind("products");
        p1.setText(null);
        p1.setPayload(Map.of("products", List.of(Map.of("productId", "1001", "title", "华为笔记本"))));
        p1.setCreatedAt(Instant.parse("2026-03-22T00:00:01Z"));

        ChatHistoryEntryDocument t2 = new ChatHistoryEntryDocument();
        t2.setId("t2");
        t2.setSessionId("sid-1");
        t2.setRole("ai");
        t2.setKind("text");
        t2.setText("我为你推荐以下几款");
        t2.setPayload(Map.of());
        t2.setCreatedAt(Instant.parse("2026-03-22T00:00:02Z"));

        ChatHistoryEntryDocument p2 = new ChatHistoryEntryDocument();
        p2.setId("p2");
        p2.setSessionId("sid-1");
        p2.setRole("ai");
        p2.setKind("products");
        p2.setText(null);
        p2.setPayload(Map.of("products", List.of(Map.of("productId", "1001", "title", "华为笔记本"))));
        p2.setCreatedAt(Instant.parse("2026-03-22T00:00:03Z"));

        when(repository.findBySessionIdOrderByCreatedAtAsc("sid-1")).thenReturn(List.of(t1, p1, t2, p2));

        assertEquals(2, service.getHistory("sid-1").getEntries().size());
        assertEquals("text", service.getHistory("sid-1").getEntries().get(0).getKind());
        assertEquals("products", service.getHistory("sid-1").getEntries().get(1).getKind());
    }

    @Test
    void appendClientSnapshot_shouldUseClientEntryId_whenProvided() {
        ChatHistoryEntryRepository repository = mock(ChatHistoryEntryRepository.class);
        ChatHistoryService service = new ChatHistoryService(new ObjectMapper(), repository);

        ChatHistoryAppendRequest req = new ChatHistoryAppendRequest();
        req.setClientEntryId("client-1");
        req.setSessionId("sid-1");
        req.setRole("ai");
        req.setKind("order-list");
        req.setPayload(Map.of("orders", List.of(Map.of("code", "o-1"))));
        req.setCreatedAt(Instant.parse("2026-03-22T00:00:00Z"));

        service.appendClientSnapshot(req);

        ArgumentCaptor<ChatHistoryEntryDocument> captor = ArgumentCaptor.forClass(ChatHistoryEntryDocument.class);
        verify(repository).save(captor.capture());
        assertEquals("client-1", captor.getValue().getId());
        assertEquals("sid-1", captor.getValue().getSessionId());
        assertEquals("order-list", captor.getValue().getKind());
    }

    @Test
    void getHistoryPage_shouldReturnLatestEntriesAndCursor_whenNoBeforeProvided() {
        ChatHistoryEntryRepository repository = mock(ChatHistoryEntryRepository.class);
        ChatHistoryService service = new ChatHistoryService(new ObjectMapper(), repository);

        ChatHistoryEntryDocument d1 = new ChatHistoryEntryDocument();
        d1.setId("1");
        d1.setSessionId("sid-1");
        d1.setRole("ai");
        d1.setKind("text");
        d1.setText("a");
        d1.setPayload(Map.of());
        d1.setCreatedAt(Instant.parse("2026-03-22T00:00:00Z"));

        ChatHistoryEntryDocument d2 = new ChatHistoryEntryDocument();
        d2.setId("2");
        d2.setSessionId("sid-1");
        d2.setRole("ai");
        d2.setKind("text");
        d2.setText("b");
        d2.setPayload(Map.of());
        d2.setCreatedAt(Instant.parse("2026-03-22T00:00:01Z"));

        ChatHistoryEntryDocument d3 = new ChatHistoryEntryDocument();
        d3.setId("3");
        d3.setSessionId("sid-1");
        d3.setRole("ai");
        d3.setKind("text");
        d3.setText("c");
        d3.setPayload(Map.of());
        d3.setCreatedAt(Instant.parse("2026-03-22T00:00:02Z"));

        when(repository.findBySessionIdOrderByCreatedAtDesc(eq("sid-1"), any(Pageable.class)))
                .thenReturn(List.of(d3, d2, d1));

        ChatHistoryPageResponse page = service.getHistoryPage("sid-1", 2, null);
        assertEquals(2, page.getEntries().size());
        assertTrue(page.isHasMore());
        assertEquals(Instant.parse("2026-03-22T00:00:01Z"), page.getNextBeforeCreatedAt());
    }

    @Test
    void getHistoryPage_shouldQueryBeforeCursor_whenBeforeProvided() {
        ChatHistoryEntryRepository repository = mock(ChatHistoryEntryRepository.class);
        ChatHistoryService service = new ChatHistoryService(new ObjectMapper(), repository);

        ChatHistoryEntryDocument d1 = new ChatHistoryEntryDocument();
        d1.setId("1");
        d1.setSessionId("sid-1");
        d1.setRole("ai");
        d1.setKind("text");
        d1.setText("a");
        d1.setPayload(Map.of());
        d1.setCreatedAt(Instant.parse("2026-03-22T00:00:00Z"));

        Instant cursor = Instant.parse("2026-03-22T00:00:01Z");
        when(repository.findBySessionIdAndCreatedAtLessThanOrderByCreatedAtDesc(eq("sid-1"), eq(cursor), any(Pageable.class)))
                .thenReturn(List.of(d1));

        ChatHistoryPageResponse page = service.getHistoryPage("sid-1", 50, cursor);
        assertEquals(1, page.getEntries().size());
        assertEquals(false, page.isHasMore());
        assertEquals(Instant.parse("2026-03-22T00:00:00Z"), page.getNextBeforeCreatedAt());
    }
}
