package cn.net.susan.sra.client.api;

import cn.net.susan.sra.client.dto.*;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "mall-product-api", contextId = "productFeignClient")
/**
 * 上游接口客户端：MallProductClient
 */
public interface MallProductClient {

    /**
     * 根据ID列表批量查询商品信息
     *
     * @param ids 商品ID列表
     * @return 商品DTO列表
     */
    @PostMapping("/v1/product/findByIds")
    List<ProductDTO> findByIds(@RequestBody List<Long> ids);

    /**
     * 根据ID查询商品详情
     *
     * @param id 商品ID
     * @return 商品详情DTO
     */
    @GetMapping("/v1/product/findDetailById")
    ProductDetailDTO findDetailById(@RequestParam("id") Long id);

    /**
     * 从ES中搜索商品
     *
     * @param productSearchConditionDTO 搜索条件
     * @return 分页的搜索结果
     */
    @PostMapping("/v1/product/searchFromES")
    ResponsePageEntity<ProductSearchResultDTO> searchFromES(@RequestBody ProductSearchConditionDTO productSearchConditionDTO);
    /**
     * 分页查询商品列表
     *
     * @param productSearchConditionDTO 搜索条件
     * @return 分页的商品列表
     */
    @PostMapping("/v1/product/searchByPage")
    ResponsePageEntity<ProductDTO> searchByPage(@RequestBody ProductSearchConditionDTO productSearchConditionDTO);
}
