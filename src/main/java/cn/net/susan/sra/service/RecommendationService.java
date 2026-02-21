package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RecommendationService {

    public RecommendationResponse recommend(RecommendationRequest request) {
        List<ProductRecommendationItem> items = new ArrayList<>();

        ProductRecommendationItem first = new ProductRecommendationItem();
        first.setProductId("P1001");
        first.setTitle("Keychron K2 Pro 机械键盘");
        first.setReason("适合长时间编码，支持多设备，预算友好");
        first.setPrice(new BigDecimal("988.00"));
        first.setInStock(true);
        items.add(first);

        ProductRecommendationItem second = new ProductRecommendationItem();
        second.setProductId("P1002");
        second.setTitle("NuPhy Air75 机械键盘");
        second.setReason("低矮键程，移动办公友好，外观设计感强");
        second.setPrice(new BigDecimal("1099.00"));
        second.setInStock(true);
        items.add(second);

        ProductRecommendationItem third = new ProductRecommendationItem();
        third.setProductId("P1003");
        third.setTitle("Logitech MX Mechanical 键盘");
        third.setReason("品牌稳定，手感均衡，适合多场景使用");
        third.setPrice(new BigDecimal("1299.00"));
        third.setInStock(false);
        items.add(third);

        return new RecommendationResponse(items);
    }
}

