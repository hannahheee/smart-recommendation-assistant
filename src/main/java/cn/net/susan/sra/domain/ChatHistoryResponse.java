package cn.net.susan.sra.domain;

import java.util.List;

public class ChatHistoryResponse {

    private String sessionId;
    private List<ChatHistoryEntry> entries;

    public ChatHistoryResponse() {
    }

    public ChatHistoryResponse(String sessionId, List<ChatHistoryEntry> entries) {
        this.sessionId = sessionId;
        this.entries = entries;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public List<ChatHistoryEntry> getEntries() {
        return entries;
    }

    public void setEntries(List<ChatHistoryEntry> entries) {
        this.entries = entries;
    }
}

