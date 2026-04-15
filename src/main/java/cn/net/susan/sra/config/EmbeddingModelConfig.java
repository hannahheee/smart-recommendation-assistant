package cn.net.susan.sra.config;

import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

/**
 * Embedding 模型选择配置。
 *
 * <p>当同时引入多个 EmbeddingProvider（例如 OpenAI 与 DashScope）时，
 * PgVectorStore 自动装配会因存在多个 EmbeddingModel Bean 而二义性失败。
 * 该配置通过提供一个主 Bean（@Primary）明确“向量入库默认模型”。
 */
@Configuration
@Slf4j
public class EmbeddingModelConfig {

    private static final String OPENAI_BEAN_NAME = "openAiEmbeddingModel";
    private static final String DASHSCOPE_BEAN_NAME = "dashscopeEmbeddingModel";

    /**
     * 选择主 EmbeddingModel。
     *
     * <p>优先读取配置 `sra.ai.embedding.provider`，可选值：`openai` / `dashscope`。
     * 未配置时默认 `dashscope`；当目标 Provider 不可用时回退到任意可用模型。
     *
     * @param candidates 运行时可用的 EmbeddingModel Bean 集合
     * @param environment 环境配置
     * @return 主 EmbeddingModel
     */
    @Bean
    @Primary
    public EmbeddingModel primaryEmbeddingModel(
            Map<String, EmbeddingModel> candidates,
            Environment environment
    ) {
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalStateException("No EmbeddingModel bean found in Spring context");
        }

        String provider = environment.getProperty("sra.ai.embedding.provider", "dashscope");
        String normalized = provider == null ? "dashscope" : provider.trim().toLowerCase();

        EmbeddingModel selected = null;
        if ("dashscope".equals(normalized)) {
            selected = candidates.get(DASHSCOPE_BEAN_NAME);
        } else {
            selected = candidates.get(OPENAI_BEAN_NAME);
        }

        if (selected == null) {
            selected = candidates.values().stream().findFirst().orElse(null);
            log.warn("embedding.model.provider.notFound, configuredProvider={}, fallbackBeanNames={}",
                    normalized, candidates.keySet());
        } else {
            log.info("embedding.model.provider.selected, provider={}, bean={}",
                    normalized, "dashscope".equals(normalized) ? DASHSCOPE_BEAN_NAME : OPENAI_BEAN_NAME);
        }

        if (selected == null) {
            throw new IllegalStateException("Unable to resolve a primary EmbeddingModel from candidates: " + candidates.keySet());
        }
        return selected;
    }
}
