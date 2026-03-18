package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ChatHistoryAppendRequest;
import cn.net.susan.sra.domain.ChatHistoryResponse;
import cn.net.susan.sra.service.ChatHistoryService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/assistant/history")
public class ChatHistoryController {

    private final ChatHistoryService chatHistoryService;

    public ChatHistoryController(ChatHistoryService chatHistoryService) {
        this.chatHistoryService = chatHistoryService;
    }

    @GetMapping
    public ChatHistoryResponse getHistory(@RequestParam("sessionId") String sessionId) {
        return chatHistoryService.getHistory(sessionId);
    }

    @PostMapping("/append")
    public Map<String, Object> append(@Valid @RequestBody ChatHistoryAppendRequest req) {
        chatHistoryService.appendClientSnapshot(req);
        return Map.of("stored", true);
    }
}

