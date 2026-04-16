package cn.net.susan.sra.workflow;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 工单状态。
 *
 * <p>用于描述人工/异步处理型事项的处理进度（提交/取消/完成）。
 */
@Getter
@AllArgsConstructor
public enum WorkOrderStatus {
    /**
     * 已提交（待处理）。
     */
    SUBMITTED(1, "已提交"),

    /**
     * 已取消（用户取消/回滚后关闭）。
     */
    CANCELED(2, "已取消"),

    /**
     * 已完成（处理结束）。
     */
    DONE(3, "已完成");

    private final int code;

    private final String description;
}
