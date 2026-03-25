package cn.net.susan.sra.domain;

import java.util.List;
/**
 * 领域对象：ChatHistoryResponse
 */

public class ChatHistoryResponse {

    private String sessionId;
    private List<ChatHistoryEntry> entries;

/**
 * 执行 ChatHistoryResponse
 */
    public ChatHistoryResponse() {
    }

/**
 * 执行 ChatHistoryResponse
 *
 * @param sessionId 参数
 * @param entries 参数
 */
    public ChatHistoryResponse(String sessionId, List<ChatHistoryEntry> entries) {
        this.sessionId = sessionId;
        this.entries = entries;
    }

/**
 * 获取 SessionId
 *
 * @return 返回值
 */
    public String getSessionId() {
        return sessionId;
    }

/**
 * 设置 SessionId
 *
 * @param sessionId 参数
 */
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

/**
 * 获取 Entries
 *
 * @return 返回值
 */
    public List<ChatHistoryEntry> getEntries() {
        return entries;
    }

/**
 * 设置 Entries
 *
 * @param entries 参数
 */
    public void setEntries(List<ChatHistoryEntry> entries) {
        this.entries = entries;
    }
}

