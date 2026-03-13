package cn.net.susan.sra.client.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户浏览记录DTO
 */
@Data
public class UserBrowsingHistoryDTO {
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
     * 浏览时间
     */
    private LocalDateTime createTime;
}
