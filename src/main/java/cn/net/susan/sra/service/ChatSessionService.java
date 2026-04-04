package cn.net.susan.sra.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.domain.ChatSession;

import java.util.List;

import org.springframework.stereotype.Service;

/**
 * 业务服务：ChatSessionService
 */
@Service
public class ChatSessionService {
    private final ConcurrentMap<String, ChatSession> sessions = new ConcurrentHashMap<>();

    /**
     * 创建Session
     *
     * @return 返回值
     */
    public ChatSession createSession() {
        String id = UUID.randomUUID().toString();
        ChatSession s = new ChatSession();
        s.setSessionId(id);
        s.setCreatedAt(Instant.now());
        s.setMessageCount(0);
        sessions.put(id, s);
        return s;
    }

    /**
     * 创建SessionWithId
     *
     * @param sessionId 参数
     * @return 返回值
     */
    public ChatSession createSessionWithId(String sessionId) {
        String id = sessionId != null ? sessionId : UUID.randomUUID().toString();
        return sessions.computeIfAbsent(id, k -> {
            ChatSession s = new ChatSession();
            s.setSessionId(k);
            s.setCreatedAt(Instant.now());
            s.setMessageCount(0);
            return s;
        });
    }

    /**
     * 查询Session
     *
     * @param sessionId 参数
     * @return 返回值
     */
    public Optional<ChatSession> findSession(String sessionId) {
        return Optional.ofNullable(sessions.get(sessionId));
    }

    /**
     * 执行 increaseCount
     *
     * @param sessionId 参数
     */
    public void increaseCount(String sessionId) {
        ChatSession s = sessions.get(sessionId);
        if (s != null) {
            s.setMessageCount(s.getMessageCount() + 1);
        }
    }

    /**
     * 更新LastRecommendedProducts
     *
     * @param sessionId 参数
     * @param products  参数
     */
    public void updateLastRecommendedProducts(String sessionId, List<ChatRecommendedProduct> products) {
        ChatSession s = sessions.get(sessionId);
        if (s != null) {
            s.setLastRecommendedProducts(products);
        }
    }
}
