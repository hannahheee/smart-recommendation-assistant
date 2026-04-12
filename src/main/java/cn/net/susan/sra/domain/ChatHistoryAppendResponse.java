package cn.net.susan.sra.domain;

public class ChatHistoryAppendResponse {

    private boolean stored;

    public ChatHistoryAppendResponse() {
    }

    public ChatHistoryAppendResponse(boolean stored) {
        this.stored = stored;
    }

    public boolean isStored() {
        return stored;
    }

    public void setStored(boolean stored) {
        this.stored = stored;
    }
}
