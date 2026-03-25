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

/**
 * 执行 ChatResponse
 */
    public ChatResponse() {
    }

/**
 * 执行 ChatResponse
 *
 * @param answer 参数
 */
    public ChatResponse(String answer) {
        this.answer = answer;
    }

/**
 * 获取 Answer
 *
 * @return 返回值
 */
    public String getAnswer() {
        return answer;
    }

/**
 * 设置 Answer
 *
 * @param answer 参数
 */
    public void setAnswer(String answer) {
        this.answer = answer;
    }
}
