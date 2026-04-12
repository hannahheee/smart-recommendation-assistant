package cn.net.susan.sra.service;

import cn.net.susan.sra.memory.ChatHistoryEntryRepository;
import cn.net.susan.sra.memory.ChatSessionDocument;
import cn.net.susan.sra.memory.ChatSessionRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatSessionServiceAutoTitleTest {

    @Test
    void should_update_title_when_default_title_and_first_user_message_present() {
        ChatSessionRepository repo = Mockito.mock(ChatSessionRepository.class);
        ChatHistoryEntryRepository historyRepo = Mockito.mock(ChatHistoryEntryRepository.class);
        ChatSessionService service = new ChatSessionService(repo, historyRepo);

        ChatSessionDocument doc = new ChatSessionDocument();
        doc.setId("sid-1");
        doc.setUserId("1");
        doc.setTitle("新会话 04-12 10:00");
        doc.setCreatedAt(Instant.parse("2026-04-12T02:00:00Z"));
        doc.setUpdatedAt(Instant.parse("2026-04-12T02:00:00Z"));

        Mockito.when(repo.findByIdAndUserId("sid-1", "1")).thenReturn(Optional.of(doc));
        Mockito.when(repo.save(Mockito.any(ChatSessionDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<ChatSessionDocument> updated = service.autoTitleIfDefault("1", "sid-1", "我想买一个送给程序员男朋友的礼物，预算5000元");

        assertTrue(updated.isPresent());
        ArgumentCaptor<ChatSessionDocument> captor = ArgumentCaptor.forClass(ChatSessionDocument.class);
        Mockito.verify(repo).save(captor.capture());
        assertEquals("我想买一个送给程序员男朋友的礼物，预算5000元", captor.getValue().getTitle());
    }
}
