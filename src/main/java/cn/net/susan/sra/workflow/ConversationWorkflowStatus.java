package cn.net.susan.sra.workflow;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 对话工作流状态。
 *
 * <p>ACTIVE 表示流程进行中；其余状态表示流程已结束（可用于历史回放与统计）。
 */
@Getter
@AllArgsConstructor
public enum ConversationWorkflowStatus {
    /**
     * 进行中（可继续对话推进节点）。
     */
    ACTIVE(1, "进行中"),

    /**
     * 已完成（流程正常结束）。
     */
    COMPLETED(2, "已完成"),

    /**
     * 已取消（用户取消/回滚后结束）。
     */
    CANCELED(3, "已取消"),

    /**
     * 已失败（达到重试上限或发生不可恢复错误）。
     */
    FAILED(4, "已失败");

    private final int code;

    private final String description;
}
