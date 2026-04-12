package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ChatHistoryAppendRequest;
import cn.net.susan.sra.domain.ChatHistoryPageResponse;
import cn.net.susan.sra.domain.ChatHistoryEntry;
import cn.net.susan.sra.domain.ChatHistoryResponse;
import cn.net.susan.sra.service.ChatHistoryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChatHistoryController.class)
/**
 * Web 控制器：ChatHistoryControllerTest
 */
class ChatHistoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ChatHistoryService chatHistoryService;

    @Test
    void should_get_history_by_sessionId() throws Exception {
        ChatHistoryEntry e = new ChatHistoryEntry();
        e.setId("e-1");
        e.setSessionId("sid-123");
        e.setRole("ai");
        e.setKind("text");
        e.setText("你好");
        e.setCreatedAt(Instant.parse("2026-03-17T00:00:00Z"));
        Mockito.when(chatHistoryService.getHistory("sid-123"))
                .thenReturn(new ChatHistoryResponse("sid-123", List.of(e)));

        mockMvc.perform(get("/api/assistant/history")
                        .header("X-User-Id", "1")
                        .param("sessionId", "sid-123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.sessionId").value("sid-123"))
                .andExpect(jsonPath("$.data.entries").isArray())
                .andExpect(jsonPath("$.data.entries[0].id").value("e-1"))
                .andExpect(jsonPath("$.data.entries[0].kind").value("text"));
    }

    @Test
    void should_get_history_page() throws Exception {
        ChatHistoryEntry e = new ChatHistoryEntry();
        e.setId("e-1");
        e.setSessionId("sid-123");
        e.setRole("ai");
        e.setKind("text");
        e.setText("你好");
        e.setCreatedAt(Instant.parse("2026-03-17T00:00:00Z"));

        Instant cursor = Instant.parse("2026-03-18T00:00:00Z");
        Mockito.when(chatHistoryService.getHistoryPage("sid-123", 20, cursor))
                .thenReturn(new ChatHistoryPageResponse(
                        "sid-123",
                        List.of(e),
                        true,
                        Instant.parse("2026-03-17T00:00:00Z")));

        mockMvc.perform(get("/api/assistant/history/page")
                        .header("X-User-Id", "1")
                        .param("sessionId", "sid-123")
                        .param("limit", "20")
                        .param("beforeCreatedAt", "2026-03-18T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.sessionId").value("sid-123"))
                .andExpect(jsonPath("$.data.entries").isArray())
                .andExpect(jsonPath("$.data.entries[0].id").value("e-1"))
                .andExpect(jsonPath("$.data.hasMore").value(true));
    }

    @Test
    void should_append_snapshot() throws Exception {
        ChatHistoryAppendRequest req = new ChatHistoryAppendRequest();
        req.setClientEntryId("client-1");
        req.setSessionId("sid-123");
        req.setRole("ai");
        req.setKind("cart");
        req.setText(null);
        req.setCreatedAt(Instant.parse("2026-03-17T00:00:00Z"));

        mockMvc.perform(post("/api/assistant/history/append")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.stored").value(true));
        Mockito.verify(chatHistoryService).appendClientSnapshot(Mockito.any(ChatHistoryAppendRequest.class), Mockito.eq("1"));
    }
}
