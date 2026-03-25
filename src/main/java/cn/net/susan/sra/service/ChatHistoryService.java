package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatHistoryAppendRequest;
import cn.net.susan.sra.domain.ChatHistoryEntry;
import cn.net.susan.sra.domain.ChatHistoryResponse;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.SendMessageResponse;
import cn.net.susan.sra.memory.ChatHistoryEntryDocument;
import cn.net.susan.sra.memory.ChatHistoryEntryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/**
 * 会话聊天历史 服务层
 *
 * 负责持久化会话内的用户输入、AI 回复以及推荐/购物车等结构化信息。
 * 当数据库不可用时自动降级到本地内存存储，保证对话主流程可用。
 *
 * @author 苏三 该项目是知识星球：java突击队 的内部项目
 * @date 2026-03-24
 */
@Service
public class ChatHistoryService {

    private final ObjectMapper objectMapper;
    private final ChatHistoryEntryRepository repository;

    private final ConcurrentMap<String, List<ChatHistoryEntry>> localFallback = new ConcurrentHashMap<>();

    public ChatHistoryService(ObjectMapper objectMapper, ChatHistoryEntryRepository repository) {
        this.objectMapper = objectMapper;
        this.repository = repository;
    }

    /**
     * 判断指定会话是否存在历史记录
     *
     * 优先查询数据库；当数据库异常时，降级查询本地内存缓存。
     *
     * @param sessionId 会话ID
     * @return 是否存在历史记录
     */
    public boolean hasHistory(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        try {
            return repository.countBySessionId(sessionId) > 0;
        } catch (DataAccessException e) {
            List<ChatHistoryEntry> local = localFallback.get(sessionId);
            return local != null && !local.isEmpty();
        }
    }

    /**
     * 查询会话历史记录
     *
     * 返回结果按 createdAt 升序排列，并对相邻重复条目与重复块进行去重。
     * 当数据库异常时，降级返回本地内存缓存的数据。
     *
     * @param sessionId 会话ID
     * @return 会话历史记录响应
     */
    public ChatHistoryResponse getHistory(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return new ChatHistoryResponse(sessionId, Collections.emptyList());
        }
        try {
            List<ChatHistoryEntryDocument> docs = repository.findBySessionIdOrderByCreatedAtAsc(sessionId);
            List<ChatHistoryEntry> entries = new ArrayList<>();
            for (ChatHistoryEntryDocument doc : docs) {
                entries.add(toEntry(doc));
            }
            return new ChatHistoryResponse(sessionId, dedupeHistory(entries));
        } catch (DataAccessException e) {
            List<ChatHistoryEntry> local = localFallback.get(sessionId);
            List<ChatHistoryEntry> safe = local == null ? Collections.emptyList() : new ArrayList<>(local);
            safe.sort((a, b) -> {
                Instant ia = a.getCreatedAt();
                Instant ib = b.getCreatedAt();
                if (ia == null && ib == null) {
                    return 0;
                }
                if (ia == null) {
                    return -1;
                }
                if (ib == null) {
                    return 1;
                }
                return ia.compareTo(ib);
            });
            return new ChatHistoryResponse(sessionId, dedupeHistory(safe));
        }
    }

    /**
     * 追加前端上传的历史快照
     *
     * 用于页面刷新/重连等场景将客户端已展示的对话内容回写到服务端存储。
     *
     * @param req 客户端历史追加请求
     */
    public void appendClientSnapshot(ChatHistoryAppendRequest req) {
        if (req == null) {
            return;
        }
        ChatHistoryEntry entry = new ChatHistoryEntry();
        entry.setId(UUID.randomUUID().toString());
        entry.setSessionId(req.getSessionId());
        entry.setRole(req.getRole());
        entry.setKind(req.getKind());
        entry.setText(req.getText());
        entry.setPayload(req.getPayload());
        entry.setCreatedAt(req.getCreatedAt() != null ? req.getCreatedAt() : Instant.now());
        append(entry);
    }

    /**
     * 记录一次完整的对话轮次
     *
     * 按需写入用户输入与 AI 输出；当响应包含推荐商品或购物车信息时，会以结构化 payload 形式额外写入，
     * 方便前端回放与后续分析。
     *
     * @param sessionId 会话ID
     * @param userId    用户ID（可为空）
     * @param userText  用户输入文本（可为空）
     * @param response  AI 响应（可为空）
     */
    public void recordChatTurn(String sessionId, Long userId, String userText, SendMessageResponse response) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        Instant now = Instant.now();
        String userIdStr = userId != null ? String.valueOf(userId) : null;

        if (userText != null && !userText.isBlank()) {
            ChatHistoryEntry userEntry = new ChatHistoryEntry();
            userEntry.setId(UUID.randomUUID().toString());
            userEntry.setSessionId(sessionId);
            userEntry.setUserId(userIdStr);
            userEntry.setRole("user");
            userEntry.setKind("text");
            userEntry.setText(userText);
            userEntry.setCreatedAt(now);
            append(userEntry);
        }

        if (response == null) {
            return;
        }

        if (response.getAnswer() != null && !response.getAnswer().isBlank()) {
            ChatHistoryEntry aiEntry = new ChatHistoryEntry();
            aiEntry.setId(UUID.randomUUID().toString());
            aiEntry.setSessionId(sessionId);
            aiEntry.setUserId(userIdStr);
            aiEntry.setRole("ai");
            aiEntry.setKind("text");
            aiEntry.setText(response.getAnswer());
            aiEntry.setCreatedAt(Instant.now());
            append(aiEntry);
        }

        List<ProductRecommendationItem> products = response.getProducts();
        if (products != null && !products.isEmpty()) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("products", objectMapper.convertValue(products, Object.class));
            ChatHistoryEntry productsEntry = new ChatHistoryEntry();
            productsEntry.setId(UUID.randomUUID().toString());
            productsEntry.setSessionId(sessionId);
            productsEntry.setUserId(userIdStr);
            productsEntry.setRole("ai");
            productsEntry.setKind("products");
            productsEntry.setPayload(payload);
            productsEntry.setCreatedAt(Instant.now());
            append(productsEntry);
        }

        if (response.getCart() != null) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("cart", objectMapper.convertValue(response.getCart(), Object.class));
            ChatHistoryEntry cartEntry = new ChatHistoryEntry();
            cartEntry.setId(UUID.randomUUID().toString());
            cartEntry.setSessionId(sessionId);
            cartEntry.setUserId(userIdStr);
            cartEntry.setRole("ai");
            cartEntry.setKind("cart");
            cartEntry.setPayload(payload);
            cartEntry.setCreatedAt(Instant.now());
            append(cartEntry);
        }
    }

    private void append(ChatHistoryEntry entry) {
        if (entry == null || entry.getSessionId() == null || entry.getSessionId().isBlank()) {
            return;
        }
        ChatHistoryEntryDocument doc = toDoc(entry);
        try {
            repository.save(doc);
        } catch (DataAccessException e) {
            localFallback.compute(entry.getSessionId(), (k, v) -> {
                List<ChatHistoryEntry> list = v == null ? new ArrayList<>() : new ArrayList<>(v);
                list.add(entry);
                return list;
            });
        }
    }

    private List<ChatHistoryEntry> dedupeHistory(List<ChatHistoryEntry> entries) {
        return dedupeRepeatedBlocks(dedupeAdjacentEntries(entries));
    }

    private List<ChatHistoryEntry> dedupeAdjacentEntries(List<ChatHistoryEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return Collections.emptyList();
        }
        List<ChatHistoryEntry> result = new ArrayList<>();
        String lastKey = null;
        for (ChatHistoryEntry e : entries) {
            if (e == null) {
                continue;
            }
            String key = buildDedupeKey(e);
            if (key.equals(lastKey)) {
                continue;
            }
            result.add(e);
            lastKey = key;
        }
        return result;
    }

    private List<ChatHistoryEntry> dedupeRepeatedBlocks(List<ChatHistoryEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return Collections.emptyList();
        }
        int n = entries.size();
        List<ChatHistoryEntry> result = new ArrayList<>(n);
        int i = 0;
        while (i < n) {
            int repeatedBlockSize = matchRepeatedBlockSize(entries, i);
            if (repeatedBlockSize > 0) {
                for (int j = 0; j < repeatedBlockSize; j += 1) {
                    result.add(entries.get(i + j));
                }
                i += repeatedBlockSize * 2;
                continue;
            }
            result.add(entries.get(i));
            i += 1;
        }
        return result;
    }

    private int matchRepeatedBlockSize(List<ChatHistoryEntry> entries, int startIndex) {
        int n = entries.size();
        for (int blockSize = 3; blockSize >= 2; blockSize -= 1) {
            int secondStart = startIndex + blockSize;
            int end = startIndex + blockSize * 2;
            if (end > n) {
                continue;
            }
            if (isSameBlock(entries, startIndex, secondStart, blockSize)) {
                return blockSize;
            }
        }
        return 0;
    }

    private boolean isSameBlock(List<ChatHistoryEntry> entries, int aStart, int bStart, int blockSize) {
        for (int j = 0; j < blockSize; j += 1) {
            ChatHistoryEntry a = entries.get(aStart + j);
            ChatHistoryEntry b = entries.get(bStart + j);
            if (a == null || b == null) {
                return false;
            }
            String aKey = buildDedupeKey(a);
            String bKey = buildDedupeKey(b);
            if (!aKey.equals(bKey)) {
                return false;
            }
            Instant ta = a.getCreatedAt();
            Instant tb = b.getCreatedAt();
            if (ta != null && tb != null) {
                long seconds = Math.abs(ta.getEpochSecond() - tb.getEpochSecond());
                if (seconds > 5) {
                    return false;
                }
            }
        }
        return true;
    }

    private String buildDedupeKey(ChatHistoryEntry entry) {
        String role = entry.getRole() != null ? entry.getRole().trim() : "";
        String kind = entry.getKind() != null ? entry.getKind().trim() : "";
        String text = entry.getText() != null ? entry.getText().trim() : "";
        String payload = "";
        try {
            if (entry.getPayload() != null && !entry.getPayload().isEmpty()) {
                payload = objectMapper.writeValueAsString(entry.getPayload());
            }
        } catch (Exception ignored) {
            payload = String.valueOf(entry.getPayload());
        }
        return role + "|" + kind + "|" + text + "|" + payload;
    }

    private ChatHistoryEntry toEntry(ChatHistoryEntryDocument doc) {
        ChatHistoryEntry entry = new ChatHistoryEntry();
        entry.setId(doc.getId());
        entry.setSessionId(doc.getSessionId());
        entry.setUserId(doc.getUserId());
        entry.setRole(doc.getRole());
        entry.setKind(doc.getKind());
        entry.setText(doc.getText());
        entry.setPayload(doc.getPayload());
        entry.setCreatedAt(doc.getCreatedAt());
        return entry;
    }

    private ChatHistoryEntryDocument toDoc(ChatHistoryEntry entry) {
        ChatHistoryEntryDocument doc = new ChatHistoryEntryDocument();
        doc.setId(entry.getId() != null ? entry.getId() : UUID.randomUUID().toString());
        doc.setSessionId(entry.getSessionId());
        doc.setUserId(entry.getUserId());
        doc.setRole(entry.getRole());
        doc.setKind(entry.getKind());
        doc.setText(entry.getText());
        doc.setPayload(entry.getPayload());
        doc.setCreatedAt(entry.getCreatedAt() != null ? entry.getCreatedAt() : Instant.now());
        return doc;
    }
}
