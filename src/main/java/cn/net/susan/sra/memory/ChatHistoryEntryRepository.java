package cn.net.susan.sra.memory;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.domain.Pageable;
/**
 * 内存存储组件：ChatHistoryEntryRepository
 */
public interface ChatHistoryEntryRepository extends MongoRepository<ChatHistoryEntryDocument, String> {

    List<ChatHistoryEntryDocument> findBySessionIdOrderByCreatedAtAsc(String sessionId);

    List<ChatHistoryEntryDocument> findBySessionIdOrderByCreatedAtDesc(String sessionId, Pageable pageable);

    List<ChatHistoryEntryDocument> findBySessionIdAndCreatedAtLessThanOrderByCreatedAtDesc(String sessionId, java.time.Instant beforeCreatedAt, Pageable pageable);

    long deleteBySessionId(String sessionId);

    long countBySessionId(String sessionId);
}
