package cn.net.susan.sra.workflow;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Mongo 文档：对话工作流实例。
 *
 * <p>用于保存“业务流程级对话”的状态，支撑断点续聊与可观测。
 * 一个会话（sessionId）在同一时间最多只会有一个 ACTIVE 实例；流程结束后将状态置为
 * COMPLETED/CANCELED/FAILED，并保留事件轨迹用于排查问题。
 *
 * <p>关键字段说明：
 * - currentNode：当前节点标识（例如 ORDER_VALIDATE）；
 * - context：跨节点共享的上下文（订单号、购物车条目ID、原因、地址等）；
 * - events：节点事件列表（用于链路回放与审计）；
 * - retryCount：重试计数（受 MAX_RETRY 限制）。
 */
@Document("conversation_workflow_instances")
@Data
public class ConversationWorkflowInstanceDocument {

    @Id
    private String id;

    @Indexed
    private String sessionId;

    @Indexed
    private Long userId;

    @Indexed
    private ConversationWorkflowType type;

    @Indexed
    private ConversationWorkflowStatus status;

    private String currentNode;

    private Map<String, Object> context;

    private List<ConversationWorkflowEvent> events;

    private int retryCount;

    private Instant createdAt;

    @Indexed
    private Instant updatedAt;
}
