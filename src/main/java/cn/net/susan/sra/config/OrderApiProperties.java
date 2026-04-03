package cn.net.susan.sra.config;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 配置类：OrderApiProperties
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "sra.order")
public class OrderApiProperties {

    private List<String> createPaths = new ArrayList<>();

    private List<String> listPaths = new ArrayList<>();
}

