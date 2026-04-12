package cn.net.susan.sra.memory;

import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ChatSessionRepository extends MongoRepository<ChatSessionDocument, String> {

    List<ChatSessionDocument> findByUserIdOrderByUpdatedAtDesc(String userId);

    Optional<ChatSessionDocument> findByIdAndUserId(String id, String userId);
}
