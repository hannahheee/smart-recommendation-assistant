package cn.net.susan.sra.memory;

import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * 会话仓储（MongoDB）。
 *
 * <p>用于管理用户会话元数据（例如会话标题、场景、预算、更新时间等），支持：
 * 1) 按用户维度列出会话（按最近更新时间排序）；
 * 2) 按“会话ID + 用户ID”读取会话（用于鉴权与数据隔离）。
 *
 * <p>数据模型：{@link ChatSessionDocument}，主键为 MongoDB 文档 ID。
 */
public interface ChatSessionRepository extends MongoRepository<ChatSessionDocument, String> {

    /**
     * 查询指定用户的全部会话，并按更新时间降序（最近更新优先）排列。
     *
     * @param userId 用户 ID
     * @return 会话列表（可能为空）
     */
    List<ChatSessionDocument> findByUserIdOrderByUpdatedAtDesc(String userId);

    /**
     * 查询某个会话是否属于指定用户，并返回会话详情。
     *
     * <p>该查询用于多租户/多用户隔离：即使外部传入会话 ID，也需要绑定 userId 才允许读取。
     *
     * @param id     会话 ID
     * @param userId 用户 ID
     * @return 会话详情；若不存在或不属于该用户则返回空
     */
    Optional<ChatSessionDocument> findByIdAndUserId(String id, String userId);
}
