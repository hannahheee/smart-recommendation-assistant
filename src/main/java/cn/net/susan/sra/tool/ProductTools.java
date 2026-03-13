package cn.net.susan.sra.tool;

import cn.net.susan.sra.client.api.MallProductClient;
import cn.net.susan.sra.client.dto.ProductDTO;
import cn.net.susan.sra.client.dto.ProductDetailDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 商品信息查询工具
 * 提供给Function Calling使用的工具集，用于获取实时商品数据
 */
@Component
@RequiredArgsConstructor
public class ProductTools {

    private final MallProductClient mallProductClient;

    /**
     * 获取指定商品的实时库存
     *
     * @param productId 商品ID
     * @return 库存数量
     */
    @Tool(description = "根据商品ID查询实时库存")
    public Integer getProductStock(Long productId) {
        List<ProductDTO> products = mallProductClient.findByIds(List.of(productId));
        if (products != null && !products.isEmpty()) {
            Integer remainQuantity = products.get(0).getRemainQuantity();
            return remainQuantity != null ? remainQuantity : 0;
        }
        return 0;
    }

    /**
     * 获取指定商品的实时价格
     *
     * @param productId 商品ID
     * @return 价格字符串
     */
    @Tool(description = "根据商品ID查询实时价格")
    public String getProductPrice(Long productId) {
        List<ProductDTO> products = mallProductClient.findByIds(List.of(productId));
        if (products != null && !products.isEmpty()) {
            return products.get(0).getPrice().toString();
        }
        return "Unknown";
    }

    /**
     * 获取指定商品的详细信息
     *
     * @param productId 商品ID
     * @return 商品详情描述
     */
    @Tool(description = "根据商品ID查询详细信息")
    public String getProductDetail(Long productId) {
        ProductDetailDTO detail = mallProductClient.findDetailById(productId);
        if (detail != null) {
            return detail.getDetail();
        }
        return "No detail found";
    }
}
