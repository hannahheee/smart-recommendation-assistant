package cn.net.susan.sra.web;

import cn.net.susan.sra.domain.ChatHistoryAppendRequest;
import cn.net.susan.sra.domain.ChatHistoryAppendResponse;
import cn.net.susan.sra.domain.ChatHistoryPageResponse;
import cn.net.susan.sra.domain.ChatHistoryResponse;
import cn.net.susan.sra.service.MemoryService;
import jakarta.validation.Valid;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Web 控制器：ChatHistoryController
 */
@RestController
@RequestMapping("/api/assistant/history")
public class ChatHistoryController {

    private final MemoryService memoryService;

    /**
     * 执行 ChatHistoryController
     *
     * @param chatHistoryService 参数
     */
    public ChatHistoryController(MemoryService memoryService) {
        this.memoryService = memoryService;
    }

    /**
     * 获取 History
     *
     * @param ("sessionId" 参数
     * @return 返回值
     */
    @GetMapping
    public ChatHistoryResponse getHistory(@RequestParam("sessionId") String sessionId) {
        return memoryService.getHistory(sessionId);
    }

    @GetMapping("/page")
    public ChatHistoryPageResponse getHistoryPage(
            @RequestParam("sessionId") String sessionId,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "beforeCreatedAt", required = false) String beforeCreatedAt) {
        Instant cursor = null;
        if (beforeCreatedAt != null && !beforeCreatedAt.isBlank()) {
            try {
                cursor = Instant.parse(beforeCreatedAt.trim());
            } catch (Exception ignored) {
                cursor = null;
            }
        }
        return memoryService.getHistoryPage(sessionId, limit, cursor);
    }

    /**
     * 执行 append
     *
     * @param req 参数
     * @return 返回值
     */
    @PostMapping("/append")
    public ChatHistoryAppendResponse append(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @Valid @RequestBody ChatHistoryAppendRequest req) {
        memoryService.appendClientSnapshot(req, userId);
        return new ChatHistoryAppendResponse(true);
    }
}
