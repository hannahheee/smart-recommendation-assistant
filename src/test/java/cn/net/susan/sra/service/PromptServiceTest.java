package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.user.UserContext;
import cn.net.susan.sra.user.UserContextHolder;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromptServiceTest {

    @Mock
    private Environment environment;

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void buildSystemPrompt_shouldUseSceneSpecificPromptAndIncludeUserProfileAndBudgetAndLastProducts_whenProvided() {
        when(environment.getProperty("sra.ai.prompt.system.chat")).thenReturn("SYS_CHAT");
        PromptService service = new PromptService(environment);

        UserContextHolder.set(UserContext.builder().userId(1L).nickname("Tom").build());

        ChatRecommendedProduct p = new ChatRecommendedProduct();
        p.setProductId("1001");
        p.setTitle("华为笔记本");

        ChatSession session = new ChatSession();
        session.setBudgetMinYuan(1000);
        session.setBudgetMaxYuan(2000);
        session.setLastRecommendedProducts(List.of(p));

        String prompt = service.buildSystemPrompt("chat", 1L, session);

        assertTrue(prompt.contains("SYS_CHAT"));
        assertTrue(prompt.contains("userId: 1"));
        assertTrue(prompt.contains("nickname: Tom"));
        assertTrue(prompt.contains("1000-2000 元"));
        assertTrue(prompt.contains("华为笔记本"));
        assertTrue(prompt.contains("productId=1001"));
    }

    @Test
    void buildSystemPrompt_shouldFallbackToDefaultPrompt_whenSceneNotFound() {
        when(environment.getProperty("sra.ai.prompt.system.unknown")).thenReturn(null);
        when(environment.getProperty("sra.ai.prompt.system.default")).thenReturn("SYS_DEFAULT");
        PromptService service = new PromptService(environment);

        String prompt = service.buildSystemPrompt("unknown", 1L, null);
        assertTrue(prompt.contains("SYS_DEFAULT"));
    }
}

