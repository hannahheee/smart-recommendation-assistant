package cn.net.susan.sra.client.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户浏览记录DTO
 */
@Data
public class UserBrowsingHistoryDTO {
    private Long id;
    private Long userId;
    private Long productId;
    private String productName;
    private String productPic;
    private LocalDateTime createTime;
}
