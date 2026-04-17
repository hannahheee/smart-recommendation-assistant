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
    private static final String PROVIDER_DASHSCOPE = "dashscope";
    private static final String PROVIDER_OPENAI = "openai";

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

        String provider = environment.getProperty("sra.ai.embedding.provider", PROVIDER_DASHSCOPE);
        String normalized = provider == null ? PROVIDER_DASHSCOPE : provider.trim().toLowerCase();

        EmbeddingModel selected = null;
        if (PROVIDER_DASHSCOPE.equals(normalized)) {
            selected = candidates.get(DASHSCOPE_BEAN_NAME);
            if (selected == null) {
                selected = findByBeanKeyOrClassName(candidates, PROVIDER_DASHSCOPE);
            }
        } else if (PROVIDER_OPENAI.equals(normalized)) {
            selected = candidates.get(OPENAI_BEAN_NAME);
            if (selected == null) {
                selected = findByBeanKeyOrClassName(candidates, PROVIDER_OPENAI);
            }
        } else {
            selected = findByBeanKeyOrClassName(candidates, normalized);
        }

        if (selected == null) {
            selected = candidates.values().stream().findFirst().orElse(null);
            log.warn("embedding.model.provider.notFound, configuredProvider={}, fallbackBeanNames={}",
                    normalized, candidates.keySet());
        } else {
            log.info("embedding.model.provider.selected, provider={}, bean={}",
                    normalized, resolveBeanName(candidates, selected));
        }

        if (selected == null) {
            throw new IllegalStateException("Unable to resolve a primary EmbeddingModel from candidates: " + candidates.keySet());
        }
        return selected;
    }

    private EmbeddingModel findByBeanKeyOrClassName(Map<String, EmbeddingModel> candidates, String hint) {
        if (hint == null || hint.isBlank()) {
            return null;
        }
        String normalized = hint.trim().toLowerCase();
        for (Map.Entry<String, EmbeddingModel> entry : candidates.entrySet()) {
            String key = entry.getKey();
            EmbeddingModel value = entry.getValue();
            if (key != null && key.toLowerCase().contains(normalized)) {
                return value;
            }
            if (value != null && value.getClass() != null) {
                String className = value.getClass().getName();
                if (className != null && className.toLowerCase().contains(normalized)) {
                    return value;
                }
            }
        }
        return null;
    }

    private String resolveBeanName(Map<String, EmbeddingModel> candidates, EmbeddingModel target) {
        if (target == null || candidates == null || candidates.isEmpty()) {
            return "unknown";
        }
        for (Map.Entry<String, EmbeddingModel> entry : candidates.entrySet()) {
            if (entry.getValue() == target) {
                return entry.getKey();
            }
        }
        return "unknown";
    }
}
