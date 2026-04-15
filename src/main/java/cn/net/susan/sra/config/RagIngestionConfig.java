package cn.net.susan.sra.config;

import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RAG 知识入库（Ingestion）相关配置。
 *
 * 该配置负责装配用于文本切分的 {@link TextSplitter}，在对商品/文档进行向量化前，
 * 先将长文本切分为语义更稳定、长度更可控的 chunk，以提升召回质量与嵌入效率。
 *
 * 配置项来源：{@code sra.ai.rag.*}（见 {@link RagProperties}）。
 */
@Configuration
@EnableConfigurationProperties(RagProperties.class)
public class RagIngestionConfig {

    /**
     * 构建 RAG 入库使用的文本切分器。
     *
     * 采用 Spring AI 提供的 {@link TokenTextSplitter}，以 token/字符约束控制 chunk 的大小与数量，
     * 避免单条文本过长导致 embedding 失败或相似度检索噪声增大。
     *
     * @param ragProperties RAG 相关配置（{@code sra.ai.rag}）
     * @return 文本切分器 Bean
     */
    @Bean
    public TextSplitter ragTextSplitter(RagProperties ragProperties) {
        RagProperties.Splitter splitter = ragProperties != null ? ragProperties.getSplitter() : null;
        int chunkSize = splitter != null ? splitter.getChunkSize() : 512;
        int maxNumChunks = splitter != null ? splitter.getMaxNumChunks() : 2000;
        int minChunkSizeChars = splitter != null ? splitter.getMinChunkSizeChars() : 350;
        int minChunkLengthToEmbed = splitter != null ? splitter.getMinChunkLengthToEmbed() : 5;
        return TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMaxNumChunks(maxNumChunks)
                .withMinChunkSizeChars(minChunkSizeChars)
                .withMinChunkLengthToEmbed(minChunkLengthToEmbed)
                .build();
    }
}
