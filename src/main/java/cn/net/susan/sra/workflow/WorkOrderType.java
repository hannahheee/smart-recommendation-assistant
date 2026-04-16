package cn.net.susan.sra.workflow;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 工单类型。
 *
 * <p>与对话工作流中的“无法直接调用上游接口落地”的业务动作对应。
 */
@Getter
@AllArgsConstructor
public enum WorkOrderType {
    /**
     * 改地址工单（用于人工/异步处理改址请求）。
     */
    ADDRESS_CHANGE(1, "改地址");

    private final int code;

    private final String description;
}
