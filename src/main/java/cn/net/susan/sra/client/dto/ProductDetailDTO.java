package cn.net.susan.sra.client.dto;

import lombok.Data;

/**
 * 商品详情DTO
 * 描述商品详情内容（通常为富文本或长文本）
 */
@Data
public class ProductDetailDTO {
    /**
     * 详情记录ID
     */
    private Long id;

    /**
     * 商品ID
     */
    private Long productId;

    /**
     * 详情内容
     */
    private String detail;
}
