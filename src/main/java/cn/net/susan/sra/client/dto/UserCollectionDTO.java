package cn.net.susan.sra.client.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户收藏记录DTO
 */
@Data
public class UserCollectionDTO {
    /**
     * 记录ID
     */
    private Long id;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 商品ID
     */
    private Long productId;

    /**
     * 商品名称
     */
    private String productName;

    /**
     * 商品图片
     */
    private String productPic;

    /**
     * 收藏时间
     */
    private LocalDateTime createTime;
}
