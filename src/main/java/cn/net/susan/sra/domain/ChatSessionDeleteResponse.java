package cn.net.susan.sra.domain;

public class ChatSessionDeleteResponse {

    private boolean deleted;

    public ChatSessionDeleteResponse() {
    }

    public ChatSessionDeleteResponse(boolean deleted) {
        this.deleted = deleted;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }
}
