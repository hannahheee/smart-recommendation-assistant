package cn.net.susan.sra.domain;

/**
 * 简单聊天响应
 * 返回对话生成的回答文本
 */
public class ChatResponse {

    /**
     * 回答内容
     */
    private String answer;

    public ChatResponse() {
    }

    public ChatResponse(String answer) {
        this.answer = answer;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }
}
