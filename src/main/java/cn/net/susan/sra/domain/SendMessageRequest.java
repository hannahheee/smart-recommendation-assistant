package cn.net.susan.sra.domain;

import jakarta.validation.constraints.NotBlank;

public class SendMessageRequest {
    @NotBlank
    private String sessionId;
    @NotBlank
    private String message;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}

