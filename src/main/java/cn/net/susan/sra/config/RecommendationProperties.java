package cn.net.susan.sra.config;

import cn.net.susan.sra.domain.ProductRecommendationItem;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * 默认推荐配置
 * 用于Redis缓存未命中或服务不可用时的降级处理
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "sra.recommendation.default")
public class RecommendationProperties {

    /**
     * 默认每日精选列表
     */
    private List<ProductRecommendationItem> dailyPicks = new ArrayList<>();

    /**
     * 默认猜你喜欢列表
     */
    private List<ProductRecommendationItem> personalized = new ArrayList<>();
}
