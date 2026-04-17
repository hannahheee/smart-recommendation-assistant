package cn.net.susan.sra.workflow;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * 仓储：对话工作流实例（MongoDB）。
 *
 * <p>按 sessionId + userId 维度读取当前 ACTIVE 工作流，用于断点续聊与多用户隔离。
 */
public interface ConversationWorkflowRepository extends MongoRepository<ConversationWorkflowInstanceDocument, String> {

    /**
     * 查询某个会话下、某个用户最新的一条指定状态工作流实例（按更新时间倒序）。
     *
     * @param sessionId 会话 ID
     * @param userId    用户 ID
     * @param status    流程状态
     * @return 实例（可能为空）
     */
    Optional<ConversationWorkflowInstanceDocument> findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(
            String sessionId,
            Long userId,
            ConversationWorkflowStatus status
    );
}
