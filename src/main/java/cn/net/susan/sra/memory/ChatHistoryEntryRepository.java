package cn.net.susan.sra.memory;

import java.util.List;
import java.time.Instant;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * 会话消息历史仓储（MongoDB）。
 *
 * <p>用于按会话维度持久化与检索聊天历史消息，支持：
 * 1) 正序/倒序拉取消息；
 * 2) 分页截断（用于 Chat Memory retrieve-size 等场景）；
 * 3) 会话级清理与统计。
 *
 * <p>数据模型：{@link ChatHistoryEntryDocument}，主键为 MongoDB 文档 ID。
 */
public interface ChatHistoryEntryRepository extends MongoRepository<ChatHistoryEntryDocument, String> {

    /**
     * 获取指定会话的全部历史消息，并按创建时间升序排列（从早到晚）。
     *
     * @param sessionId 会话 ID
     * @return 历史消息列表（可能为空）
     */
    List<ChatHistoryEntryDocument> findBySessionIdOrderByCreatedAtAsc(String sessionId);

    /**
     * 获取指定会话的历史消息，并按创建时间降序排列（从晚到早），支持分页。
     *
     * <p>常用于只取最近 N 条消息（pageable 的 pageSize 即 N）。
     *
     * @param sessionId 会话 ID
     * @param pageable 分页参数
     * @return 历史消息列表（可能为空）
     */
    List<ChatHistoryEntryDocument> findBySessionIdOrderByCreatedAtDesc(String sessionId, Pageable pageable);

    /**
     * 获取指定会话中“早于某个时间点”的历史消息，并按创建时间降序排列，支持分页。
     *
     * <p>常用于基于游标的增量翻页：先取最新一页，得到最早一条的 createdAt，
     * 再用该时间点作为 beforeCreatedAt 继续向前翻。
     *
     * @param sessionId        会话 ID
     * @param beforeCreatedAt  游标时间（不包含该时间点本身）
     * @param pageable         分页参数
     * @return 历史消息列表（可能为空）
     */
    List<ChatHistoryEntryDocument> findBySessionIdAndCreatedAtLessThanOrderByCreatedAtDesc(
            String sessionId,
            Instant beforeCreatedAt,
            Pageable pageable
    );

    /**
     * 删除指定会话的全部历史消息。
     *
     * @param sessionId 会话 ID
     * @return 删除条数
     */
    long deleteBySessionId(String sessionId);

    /**
     * 统计指定会话的历史消息条数。
     *
     * @param sessionId 会话 ID
     * @return 消息条数
     */
    long countBySessionId(String sessionId);
}
