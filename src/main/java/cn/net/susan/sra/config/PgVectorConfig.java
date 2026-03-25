package cn.net.susan.sra.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
/**
 * 配置类：PgVectorConfig
 */
public class PgVectorConfig {

    /**
     * 自动初始化 PgVector 扩展
     * 防止因未手动创建 extension 导致 "vector type not found" 错误
     */
    @Bean
    CommandLineRunner initVectorStore(JdbcTemplate jdbcTemplate) {
        return args -> {
            jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS vector");
            jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS hstore");
            jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS \"uuid-ossp\"");
        };
    }
}
