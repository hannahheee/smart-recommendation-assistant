package cn.net.susan.sra.config;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * RAG（Retrieval-Augmented Generation）相关配置属性。
 *
 * <p>该配置用于集中管理“知识入库”和“检索增强”链路中可调参数，例如文本切分策略、CMS 文档采集范围等。
 * 所有配置均以 {@code sra.ai.rag} 为前缀注入。</p>
 */
@Data
@ConfigurationProperties(prefix = "sra.ai.rag")
public class RagProperties {

    /**
     * 文本切分策略配置（用于入库前的 chunk 生成）。
     */
    private Splitter splitter = new Splitter();

    /**
     * CMS 文档采集配置（用于从内容源拉取并入库）。
     */
    private Cms cms = new Cms();

    @Data
    public static class Splitter {
        /**
         * 单个 chunk 的目标大小（以 token/近似 token 的长度为准），过小会降低语义完整性，过大可能影响 embedding 与检索质量。
         */
        private int chunkSize = 512;

        /**
         * 允许切分出的最大 chunk 数量，用于限制极长文本的入库成本，避免一次入库产生过多碎片。
         */
        private int maxNumChunks = 2000;

        /**
         * 允许切分出的最小 chunk 字符数；过短的 chunk 往往缺少语义信息，会降低召回精度。
         */
        private int minChunkSizeChars = 350;

        /**
         * 参与向量化（embedding）的最小 chunk 长度阈值；低于该阈值的片段将被跳过以避免噪声向量。
         */
        private int minChunkLengthToEmbed = 5;
    }

    @Data
    public static class Cms {
        /**
         * 帮助中心/FAQ 类文档采集配置。
         */
        private HelpDocs helpDocs = new HelpDocs();

        @Data
        public static class HelpDocs {
            /**
             * CMS 文档路径/URL 的匹配模式列表（用于筛选需要入库的文档）。
             *
             * <p>示例：{@code ["/help/**", "/docs/faq/**"]}（具体匹配规则取决于采集实现）。</p>
             */
            private List<String> patterns = new ArrayList<>();
        }
    }
}
