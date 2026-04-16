package cn.net.susan.sra.workflow;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 对话工作流类型。
 *
 * <p>用于标识当前会话进入的是哪条业务流程链路，驱动状态机选择不同的节点集合。
 */
@Getter
@AllArgsConstructor
public enum ConversationWorkflowType {
    /**
     * 下单/结算流程（确认条目→校验→提交订单→支付引导）。
     */
    ORDER_CHECKOUT(1, "下单结算"),

    /**
     * 售后流程（收集证据/原因→规则判断→提交售后）。
     */
    AFTER_SALE(2, "售后"),

    /**
     * 评价流程（收集评分/内容/匿名→提交评价）。
     */
    REVIEW(3, "评价"),

    /**
     * 改地址流程（收集订单号/新地址→提交改址请求/工单）。
     */
    ADDRESS_CHANGE(4, "改地址");

    private final int code;

    private final String description;
}
