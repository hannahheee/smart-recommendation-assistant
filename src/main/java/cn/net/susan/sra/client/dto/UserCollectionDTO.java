package cn.net.susan.sra.client.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户收藏记录DTO
 */
@Data
public class UserCollectionDTO {
    private Long id;
    private Long userId;
    private Long productId;
    private String productName;
    private String productPic;
    private LocalDateTime createTime;
}
