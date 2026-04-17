package cn.net.susan.sra.workflow;

import java.time.Instant;
import lombok.Data;

/**
 * 对话工作流事件。
 *
 * <p>用于记录工作流在某个节点发生的关键动作（进入/校验/提交/重试/回滚等），
 * 作为链路回放与排障依据。
 */
@Data
public class ConversationWorkflowEvent {
    private Instant at;
    private String node;
    private String action;
    private String message;
}
