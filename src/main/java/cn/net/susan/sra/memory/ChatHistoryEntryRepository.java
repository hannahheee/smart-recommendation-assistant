package cn.net.susan.sra.memory;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
/**
 * 内存存储组件：ChatHistoryEntryRepository
 */

public interface ChatHistoryEntryRepository extends MongoRepository<ChatHistoryEntryDocument, String> {

    List<ChatHistoryEntryDocument> findBySessionIdOrderByCreatedAtAsc(String sessionId);

    long countBySessionId(String sessionId);
}

