package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.tool.ProductTools;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.QuestionAnswerAdvisor;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

/**
 * 智能导购助手服务
 * 结合RAG（检索增强生成）和Function Calling（工具调用）提供智能对话能力
 */
@Service
@RequiredArgsConstructor
public class ShoppingAssistantService {

    private final ChatClient.Builder chatClientBuilder;
    private final VectorStore vectorStore;
    private final ProductTools productTools;

    /**
     * 处理用户聊天请求
     * 1. 配置ChatClient，集成ProductTools
     * 2. 使用QuestionAnswerAdvisor进行RAG检索增强
     * 3. 调用LLM生成回答，必要时自动调用工具获取实时数据
     *
     * @param request 聊天请求
     * @return AI回复内容
     */
    public String chat(ChatRequest request) {
        String message = request.getMessage();
        
        // 构建具备工具调用能力的ChatClient
        ChatClient chatClient = chatClientBuilder
                .defaultTools(productTools)
                .build();

        // 发起对话，注入RAG顾问
        return chatClient.prompt()
                .user(message)
                .advisors(new QuestionAnswerAdvisor(vectorStore, SearchRequest.builder().build()))
                .call()
                .content();
    }
}
