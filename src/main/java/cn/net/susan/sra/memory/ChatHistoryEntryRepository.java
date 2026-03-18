package cn.net.susan.sra.memory;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ChatHistoryEntryRepository extends MongoRepository<ChatHistoryEntryDocument, String> {

    List<ChatHistoryEntryDocument> findBySessionIdOrderByCreatedAtAsc(String sessionId);

    long countBySessionId(String sessionId);
}

