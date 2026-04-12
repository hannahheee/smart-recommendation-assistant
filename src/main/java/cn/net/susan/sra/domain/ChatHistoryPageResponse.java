package cn.net.susan.sra.domain;

import java.time.Instant;
import java.util.List;

public class ChatHistoryPageResponse {

    private String sessionId;
    private List<ChatHistoryEntry> entries;
    private boolean hasMore;
    private Instant nextBeforeCreatedAt;

    public ChatHistoryPageResponse() {
    }

    public ChatHistoryPageResponse(String sessionId, List<ChatHistoryEntry> entries, boolean hasMore, Instant nextBeforeCreatedAt) {
        this.sessionId = sessionId;
        this.entries = entries;
        this.hasMore = hasMore;
        this.nextBeforeCreatedAt = nextBeforeCreatedAt;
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

    public boolean isHasMore() {
        return hasMore;
    }

    public void setHasMore(boolean hasMore) {
        this.hasMore = hasMore;
    }

    public Instant getNextBeforeCreatedAt() {
        return nextBeforeCreatedAt;
    }

    public void setNextBeforeCreatedAt(Instant nextBeforeCreatedAt) {
        this.nextBeforeCreatedAt = nextBeforeCreatedAt;
    }
}
