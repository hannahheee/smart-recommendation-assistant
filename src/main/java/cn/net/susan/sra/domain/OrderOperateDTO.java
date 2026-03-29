package cn.net.susan.sra.domain;

import cn.net.susan.sra.client.dto.OrderEvaluateProductItemDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.List;
import lombok.Data;

@Data
@Schema(description = "订单操作请求参数")
/**
 * 领域对象：OrderOperateDTO
 */
public class OrderOperateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "用户ID")
    private Long userId;

    @NotBlank(message = "订单编码不能为空")
    @Schema(description = "订单编码")
    private String tradeCode;

    @Schema(description = "退货/售后原因")
    private String reason;

    @Schema(description = "售后类型（ONLY_REFUND=仅退款，RETURN_REFUND=退货退款）")
    private String afterSaleType;

    @Schema(description = "支付渠道（alipay/wechat）")
    private String payChannel;

    @Schema(description = "评分（1~5）")
    private Integer score;

    @Schema(description = "评价内容")
    private String content;

    @Schema(description = "是否匿名")
    private Boolean anonymous;

    @Schema(description = "评价图片URL列表")
    private List<String> images;

    @Schema(description = "商品评价明细")
    private List<OrderEvaluateProductItemDTO> itemReviews;
}
