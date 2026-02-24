package cn.net.susan.sra;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootApplication
@EnableFeignClients(basePackages = {"cn.net.susan"})
@EnableDiscoveryClient
@EnableScheduling
public class SmartRecommendationAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartRecommendationAssistantApplication.class, args);
    }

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

