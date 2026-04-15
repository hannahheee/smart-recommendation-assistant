package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatHistoryAppendRequest;
import cn.net.susan.sra.domain.ChatHistoryPageResponse;
import cn.net.susan.sra.domain.ChatHistoryResponse;
import cn.net.susan.sra.domain.SendMessageResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.AbstractChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * 记忆能力统一门面服务。
 *
 * <p>该类对外收敛 Memory 相关能力，统一管理：
 * 1) ChatClient 记忆注入（Advisor + 会话参数）；
 * 2) 会话历史读写（查询、分页、追加、清理）；
 * 3) 对话轮次落库（用户消息与 AI 回复）。
 *
 * <p>设计上作为编排层与底层历史存储之间的稳定接口，降低上层对
 * {@link ChatHistoryService} 细节的直接耦合。
 */
@Service
public class MemoryService {

    private final ChatHistoryService chatHistoryService;
    private final MessageChatMemoryAdvisor memoryAdvisor;

    @Value("${sra.ai.memory.retrieve-size:20}")
    private int memoryRetrieveSize;

    /**
     * 构造统一记忆服务，并预创建可复用的 Message 记忆 Advisor。
     *
     * @param chatHistoryService 历史存储服务
     */
    public MemoryService(ChatHistoryService chatHistoryService) {
        this.chatHistoryService = chatHistoryService;
        this.memoryAdvisor = MessageChatMemoryAdvisor.builder(chatHistoryService).build();
    }

    /**
     * 为当前对话请求注入记忆能力。
     *
     * <p>注入内容包括会话 ID 与记忆检索条数，用于让模型在当前请求中携带
     * 指定会话的最近历史上下文。
     *
     * @param spec      ChatClient 请求规格
     * @param sessionId 会话 ID
     * @return 注入后的请求规格；当入参无效时返回原对象
     */
    public ChatClient.ChatClientRequestSpec applyMemory(ChatClient.ChatClientRequestSpec spec, String sessionId) {
        if (spec == null || sessionId == null || sessionId.isBlank()) {
            return spec;
        }
        spec = spec.advisors(memoryAdvisor);
        spec = spec.advisors(a -> a.param(AbstractChatMemoryAdvisor.CHAT_MEMORY_CONVERSATION_ID_KEY, sessionId)
                .param(AbstractChatMemoryAdvisor.CHAT_MEMORY_RETRIEVE_SIZE_KEY, memoryRetrieveSize));
        return spec;
    }

    /**
     * 判断会话是否存在可用历史记录。
     *
     * @param sessionId 会话 ID
     * @return true 表示存在历史，false 表示不存在或会话 ID 非法
     */
    public boolean hasHistory(String sessionId) {
        return chatHistoryService.hasHistory(sessionId);
    }

    /**
     * 查询完整会话历史（按时间正序）。
     *
     * @param sessionId 会话 ID
     * @return 历史响应对象
     */
    public ChatHistoryResponse getHistory(String sessionId) {
        return chatHistoryService.getHistory(sessionId);
    }

    /**
     * 按游标分页查询会话历史。
     *
     * @param sessionId       会话 ID
     * @param limit           页大小
     * @param beforeCreatedAt 分页游标（查询该时间点之前的记录）
     * @return 分页历史响应对象
     */
    public ChatHistoryPageResponse getHistoryPage(String sessionId, Integer limit, Instant beforeCreatedAt) {
        return chatHistoryService.getHistoryPage(sessionId, limit, beforeCreatedAt);
    }

    /**
     * 追加客户端侧历史快照。
     *
     * <p>用于刷新、断线重连等场景回写前端已展示内容，保持服务端历史连续性。
     *
     * @param request 快照请求
     * @param userId  用户 ID（可为空）
     */
    public void appendClientSnapshot(ChatHistoryAppendRequest request, String userId) {
        chatHistoryService.appendClientSnapshot(request, userId);
    }

    /**
     * 记录一次完整对话轮次。
     *
     * @param sessionId 会话 ID
     * @param userId    用户 ID
     * @param userText  用户输入
     * @param response  AI 响应（含文本/商品/购物车等结构化内容）
     */
    public void recordChatTurn(String sessionId, Long userId, String userText, SendMessageResponse response) {
        chatHistoryService.recordChatTurn(sessionId, userId, userText, response);
    }

    /**
     * 清理指定会话的全部历史记录。
     *
     * @param sessionId 会话 ID
     */
    public void clearSessionHistory(String sessionId) {
        chatHistoryService.clear(sessionId);
    }
}
