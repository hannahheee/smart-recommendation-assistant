package cn.net.susan.sra.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import java.io.Serializable;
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

    @Schema(description = "支付渠道（alipay/wechat）")
    private String payChannel;
}
