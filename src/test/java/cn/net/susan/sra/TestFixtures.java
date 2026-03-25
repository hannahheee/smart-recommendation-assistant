package cn.net.susan.sra;

import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationResponse;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class TestFixtures {

    private TestFixtures() {
    }

/**
 * 执行 recommendationResponse
 *
 * @return 返回值
 */
    public static RecommendationResponse recommendationResponse() {
        List<ProductRecommendationItem> items = new ArrayList<>();

        ProductRecommendationItem first = new ProductRecommendationItem();
        first.setProductId("P1001");
        first.setTitle("Keychron K2 Pro 机械键盘");
        first.setReason("测试推荐数据");
        first.setSpec("87键 | 热插拔 | 蓝牙5.1");
        first.setPrice(new BigDecimal("999.00"));
        first.setInStock(true);
        first.setSaleCount(1234);
        items.add(first);

        return new RecommendationResponse(items);
    }
}
