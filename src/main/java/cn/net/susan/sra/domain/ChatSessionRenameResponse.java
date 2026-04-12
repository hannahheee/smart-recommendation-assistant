package cn.net.susan.sra.domain;

public class ChatSessionRenameResponse {

    private boolean updated;

    public ChatSessionRenameResponse() {
    }

    public ChatSessionRenameResponse(boolean updated) {
        this.updated = updated;
    }

    public boolean isUpdated() {
        return updated;
    }

    public void setUpdated(boolean updated) {
        this.updated = updated;
    }
}
