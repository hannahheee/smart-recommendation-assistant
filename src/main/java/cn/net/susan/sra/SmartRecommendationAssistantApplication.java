package cn.net.susan.sra;

import cn.net.susan.sra.client.config.FeignClientLoggingConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 启动类
 */
@SpringBootApplication
@EnableFeignClients(basePackages = {"cn.net.susan"}, defaultConfiguration = FeignClientLoggingConfig.class)
@EnableDiscoveryClient
@EnableScheduling
public class SmartRecommendationAssistantApplication {

    /**
     * 执行 main
     *
     * @param args 参数
     */
    public static void main(String[] args) {
        SpringApplication.run(SmartRecommendationAssistantApplication.class, args);
    }
}
