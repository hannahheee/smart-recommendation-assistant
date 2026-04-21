package cn.net.susan.sra.config;

import java.net.SocketException;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.document.Document;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.web.client.ResourceAccessException;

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
        return wrapWithRetryIfEnabled(selected, environment);
    }

    private EmbeddingModel wrapWithRetryIfEnabled(EmbeddingModel target, Environment environment) {
        if (target == null || target instanceof RetryingEmbeddingModel) {
            return target;
        }
        boolean enabled = Boolean.parseBoolean(environment.getProperty("sra.ai.embedding.retry.enabled", "true"));
        if (!enabled) {
            return target;
        }
        int maxAttempts = parseInt(environment.getProperty("sra.ai.embedding.retry.maxAttempts"), 3);
        long backoffMillis = parseLong(environment.getProperty("sra.ai.embedding.retry.backoffMillis"), 200L);
        long maxBackoffMillis = parseLong(environment.getProperty("sra.ai.embedding.retry.maxBackoffMillis"), 2_000L);
        long jitterMillis = parseLong(environment.getProperty("sra.ai.embedding.retry.jitterMillis"), 100L);
        return new RetryingEmbeddingModel(target, maxAttempts, backoffMillis, maxBackoffMillis, jitterMillis);
    }

    private int parseInt(String value, int defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private long parseLong(String value, long defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (Exception ignored) {
            return defaultValue;
        }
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

    static final class RetryingEmbeddingModel implements EmbeddingModel {

        private final EmbeddingModel delegate;
        private final int maxAttempts;
        private final long baseBackoffMillis;
        private final long maxBackoffMillis;
        private final long jitterMillis;

        RetryingEmbeddingModel(
                EmbeddingModel delegate,
                int maxAttempts,
                long baseBackoffMillis,
                long maxBackoffMillis,
                long jitterMillis
        ) {
            this.delegate = delegate;
            this.maxAttempts = Math.max(1, maxAttempts);
            this.baseBackoffMillis = Math.max(0L, baseBackoffMillis);
            this.maxBackoffMillis = Math.max(0L, maxBackoffMillis);
            this.jitterMillis = Math.max(0L, jitterMillis);
        }

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            return executeWithRetry(() -> delegate.call(request), "call");
        }

        @Override
        public float[] embed(Document document) {
            return executeWithRetry(() -> delegate.embed(document), "embed_document");
        }

        private <T> T executeWithRetry(ThrowingSupplier<T> supplier, String op) {
            Throwable last = null;
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                try {
                    return supplier.get();
                } catch (Throwable ex) {
                    last = ex;
                    if (!isRetryable(ex) || attempt >= maxAttempts) {
                        if (ex instanceof RuntimeException re) {
                            throw re;
                        }
                        throw new RuntimeException(ex);
                    }
                    sleepBackoff(op, attempt, ex);
                }
            }
            if (last instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException(last);
        }

        private void sleepBackoff(String op, int attempt, Throwable ex) {
            long exponential = baseBackoffMillis <= 0 ? 0 : (baseBackoffMillis * (1L << Math.min(10, attempt - 1)));
            long delay = maxBackoffMillis > 0 ? Math.min(exponential, maxBackoffMillis) : exponential;
            if (jitterMillis > 0) {
                delay += ThreadLocalRandom.current().nextLong(0, jitterMillis + 1);
            }
            if (delay <= 0) {
                return;
            }
            log.warn("embedding.retry, op={}, attempt={}, maxAttempts={}, delayMs={}, err={}",
                    op, attempt, maxAttempts, delay, ex.getClass().getSimpleName());
            try {
                Thread.sleep(delay);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }

        private boolean isRetryable(Throwable ex) {
            if (ex == null) {
                return false;
            }
            if (ex instanceof ResourceAccessException) {
                return true;
            }
            if (ex instanceof SocketException) {
                return true;
            }
            Throwable cause = ex.getCause();
            if (cause != null && cause != ex) {
                return isRetryable(cause);
            }
            return false;
        }

        @FunctionalInterface
        private interface ThrowingSupplier<T> {
            T get() throws Throwable;
        }
    }
}
