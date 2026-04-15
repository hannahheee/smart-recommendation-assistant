package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatHistoryAppendRequest;
import cn.net.susan.sra.domain.ChatHistoryEntry;
import cn.net.susan.sra.domain.ChatHistoryPageResponse;
import cn.net.susan.sra.domain.ChatHistoryResponse;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.SendMessageResponse;
import cn.net.susan.sra.memory.ChatHistoryEntryDocument;
import cn.net.susan.sra.memory.ChatHistoryEntryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.beans.factory.annotation.Value;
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
public class ChatHistoryService implements ChatMemory {

    private final ObjectMapper objectMapper;
    private final ChatHistoryEntryRepository repository;

    @Value("${sra.ai.memory.write-through:false}")
    private boolean memoryWriteThrough = false;

    @Value("${sra.ai.history.fallback.enabled:true}")
    private boolean fallbackEnabled = true;

    @Value("${sra.ai.history.fallback.max-sessions:2000}")
    private int fallbackMaxSessions = 2000;

    @Value("${sra.ai.history.fallback.max-entries-per-session:500}")
    private int fallbackMaxEntriesPerSession = 500;

    @Autowired(required = false)
    private ObjectProvider<ChatSessionService> chatSessionServiceProvider;

    private final Map<String, ArrayDeque<ChatHistoryEntry>> localFallback = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true));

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
            List<ChatHistoryEntry> local = getLocalEntries(sessionId);
            return !local.isEmpty();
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
            List<ChatHistoryEntry> safe = getLocalEntries(sessionId);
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
     * 分页查询会话历史记录
     *
     * 返回结果按 createdAt 升序排列；分页采用“从最新往更早翻页”的游标方式：
     * - 不传 beforeCreatedAt：返回最新 limit 条
     * - 传 beforeCreatedAt：返回 createdAt 严格早于 beforeCreatedAt 的最新 limit 条
     *
     * 当数据库异常时，降级使用本地内存缓存的数据进行分页。
     *
     * @param sessionId       会话ID
     * @param limit           每页条数（默认 50，最大 200）
     * @param beforeCreatedAt 游标时间（可为空）
     * @return 分页结果：sessionId、entries、hasMore、nextBeforeCreatedAt
     */
    public ChatHistoryPageResponse getHistoryPage(String sessionId, Integer limit, Instant beforeCreatedAt) {
        String sid = sessionId == null ? "" : sessionId.trim();
        int size = limit == null ? 50 : limit;
        if (size <= 0) {
            size = 50;
        }
        if (size > 200) {
            size = 200;
        }
        if (sid.isBlank()) {
            return new ChatHistoryPageResponse(sid, Collections.emptyList(), false, null);
        }

        try {
            Pageable pageable = PageRequest.of(0, size + 1);
            List<ChatHistoryEntryDocument> docs = beforeCreatedAt == null
                    ? repository.findBySessionIdOrderByCreatedAtDesc(sid, pageable)
                    : repository.findBySessionIdAndCreatedAtLessThanOrderByCreatedAtDesc(sid, beforeCreatedAt, pageable);
            boolean hasMore = docs.size() > size;
            List<ChatHistoryEntryDocument> pageDocs = hasMore ? docs.subList(0, size) : docs;
            List<ChatHistoryEntry> entries = new ArrayList<>();
            for (ChatHistoryEntryDocument doc : pageDocs) {
                entries.add(toEntry(doc));
            }
            entries.sort((a, b) -> {
                Instant ia = a.getCreatedAt();
                Instant ib = b.getCreatedAt();
                if (ia == null && ib == null) {
                    return String.valueOf(a.getId()).compareTo(String.valueOf(b.getId()));
                }
                if (ia == null) {
                    return -1;
                }
                if (ib == null) {
                    return 1;
                }
                int cmp = ia.compareTo(ib);
                if (cmp != 0) {
                    return cmp;
                }
                return String.valueOf(a.getId()).compareTo(String.valueOf(b.getId()));
            });

            Instant nextBefore = entries.isEmpty() ? null : entries.get(0).getCreatedAt();
            return new ChatHistoryPageResponse(sid, entries, hasMore, nextBefore);
        } catch (DataAccessException e) {
            List<ChatHistoryEntry> safe = getLocalEntries(sid);
            safe.sort((a, b) -> {
                Instant ia = a.getCreatedAt();
                Instant ib = b.getCreatedAt();
                if (ia == null && ib == null) {
                    return String.valueOf(b.getId()).compareTo(String.valueOf(a.getId()));
                }
                if (ia == null) {
                    return 1;
                }
                if (ib == null) {
                    return -1;
                }
                int cmp = ib.compareTo(ia);
                if (cmp != 0) {
                    return cmp;
                }
                return String.valueOf(b.getId()).compareTo(String.valueOf(a.getId()));
            });
            List<ChatHistoryEntry> filtered = new ArrayList<>();
            for (ChatHistoryEntry entry : safe) {
                if (beforeCreatedAt == null) {
                    filtered.add(entry);
                    continue;
                }
                Instant createdAt = entry.getCreatedAt();
                if (createdAt != null && createdAt.isBefore(beforeCreatedAt)) {
                    filtered.add(entry);
                }
            }
            boolean hasMore = filtered.size() > size;
            List<ChatHistoryEntry> page = hasMore ? filtered.subList(0, size) : filtered;
            page.sort((a, b) -> {
                Instant ia = a.getCreatedAt();
                Instant ib = b.getCreatedAt();
                if (ia == null && ib == null) {
                    return String.valueOf(a.getId()).compareTo(String.valueOf(b.getId()));
                }
                if (ia == null) {
                    return -1;
                }
                if (ib == null) {
                    return 1;
                }
                int cmp = ia.compareTo(ib);
                if (cmp != 0) {
                    return cmp;
                }
                return String.valueOf(a.getId()).compareTo(String.valueOf(b.getId()));
            });
            Instant nextBefore = page.isEmpty() ? null : page.get(0).getCreatedAt();
            return new ChatHistoryPageResponse(sid, page, hasMore, nextBefore);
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
        appendClientSnapshot(req, null);
    }

    public void appendClientSnapshot(ChatHistoryAppendRequest req, String userId) {
        if (req == null) {
            return;
        }
        String clientEntryId = req.getClientEntryId() != null ? req.getClientEntryId().trim() : "";
        ChatHistoryEntry entry = new ChatHistoryEntry();
        entry.setId(!clientEntryId.isBlank() ? clientEntryId : UUID.randomUUID().toString());
        entry.setSessionId(req.getSessionId());
        entry.setUserId(userId != null && !userId.trim().isBlank() ? userId.trim() : null);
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
            if (chatSessionServiceProvider != null && userIdStr != null && !userIdStr.isBlank()) {
                ChatSessionService chatSessionService = chatSessionServiceProvider.getIfAvailable();
                if (chatSessionService != null) {
                    chatSessionService.autoTitleIfDefault(userIdStr, sessionId, userText);
                }
            }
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
            String userId = entry.getUserId() != null ? entry.getUserId().trim() : "";
            if (!userId.isBlank() && chatSessionServiceProvider != null) {
                ChatSessionService chatSessionService = chatSessionServiceProvider.getIfAvailable();
                if (chatSessionService != null) {
                    chatSessionService.touch(userId, entry.getSessionId(), entry.getCreatedAt());
                }
            }
        } catch (DataAccessException e) {
            appendToLocal(entry.getSessionId(), entry);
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

    @Override
    public void add(String conversationId, List<Message> messages) {
        if (!memoryWriteThrough) {
            return;
        }
        if (conversationId == null || conversationId.isBlank() || messages == null || messages.isEmpty()) {
            return;
        }
        Instant base = Instant.now();
        for (int i = 0; i < messages.size(); i++) {
            Message message = messages.get(i);
            if (message == null) {
                continue;
            }
            String role;
            if (message instanceof UserMessage) {
                role = "user";
            } else if (message instanceof AssistantMessage) {
                role = "ai";
            } else {
                continue;
            }
            String text = message.getText() != null ? message.getText() : "";
            if (text.isBlank()) {
                continue;
            }
            ChatHistoryEntry entry = new ChatHistoryEntry();
            entry.setId(UUID.randomUUID().toString());
            entry.setSessionId(conversationId);
            entry.setUserId("");
            entry.setRole(role);
            entry.setKind("text");
            entry.setText(text);
            entry.setPayload(Collections.emptyMap());
            entry.setCreatedAt(base.plusMillis(i));

            try {
                repository.save(toDoc(entry));
            } catch (DataAccessException e) {
                appendToLocal(conversationId, entry);
            }
        }
    }

    @Override
    public List<Message> get(String conversationId, int lastN) {
        if (conversationId == null || conversationId.isBlank() || lastN <= 0) {
            return Collections.emptyList();
        }
        try {
            int querySize = Math.min(200, Math.max(lastN * 4, lastN));
            List<ChatHistoryEntryDocument> docs = repository.findBySessionIdOrderByCreatedAtDesc(conversationId, PageRequest.of(0, querySize));
            if (docs == null || docs.isEmpty()) {
                return Collections.emptyList();
            }
            List<Message> result = new ArrayList<>(lastN);
            for (int i = docs.size() - 1; i >= 0; i--) {
                ChatHistoryEntryDocument doc = docs.get(i);
                if (doc == null) {
                    continue;
                }
                String kind = doc.getKind() != null ? doc.getKind().trim() : "";
                if (!"text".equalsIgnoreCase(kind)) {
                    continue;
                }
                String role = doc.getRole() != null ? doc.getRole().trim() : "";
                String text = doc.getText() != null ? doc.getText() : "";
                if (text.isBlank()) {
                    continue;
                }
                if ("user".equalsIgnoreCase(role)) {
                    result.add(new UserMessage(text));
                } else if ("ai".equalsIgnoreCase(role) || "assistant".equalsIgnoreCase(role)) {
                    result.add(new AssistantMessage(text));
                }
            }
            if (result.size() <= lastN) {
                return result;
            }
            return result.subList(result.size() - lastN, result.size());
        } catch (DataAccessException e) {
            List<ChatHistoryEntry> local = getLocalEntries(conversationId);
            if (local.isEmpty()) {
                return Collections.emptyList();
            }
            List<Message> result = new ArrayList<>(lastN);
            for (ChatHistoryEntry entry : local) {
                if (entry == null) {
                    continue;
                }
                String kind = entry.getKind() != null ? entry.getKind().trim() : "";
                if (!"text".equalsIgnoreCase(kind)) {
                    continue;
                }
                String role = entry.getRole() != null ? entry.getRole().trim() : "";
                String text = entry.getText() != null ? entry.getText() : "";
                if (text.isBlank()) {
                    continue;
                }
                if ("user".equalsIgnoreCase(role)) {
                    result.add(new UserMessage(text));
                } else if ("ai".equalsIgnoreCase(role) || "assistant".equalsIgnoreCase(role)) {
                    result.add(new AssistantMessage(text));
                }
            }
            if (result.size() <= lastN) {
                return result;
            }
            return result.subList(result.size() - lastN, result.size());
        }
    }

    @Override
    public void clear(String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            return;
        }
        try {
            repository.deleteBySessionId(conversationId);
        } catch (DataAccessException ignored) {
        }
        if (fallbackEnabled) {
            localFallback.remove(conversationId);
        }
    }

    private List<ChatHistoryEntry> getLocalEntries(String sessionId) {
        if (!fallbackEnabled) {
            return Collections.emptyList();
        }
        ArrayDeque<ChatHistoryEntry> deque = localFallback.get(sessionId);
        if (deque == null || deque.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(deque);
    }

    private void appendToLocal(String sessionId, ChatHistoryEntry entry) {
        if (!fallbackEnabled) {
            return;
        }
        if (sessionId == null || sessionId.isBlank() || entry == null) {
            return;
        }
        int maxSessions = Math.max(1, fallbackMaxSessions);
        int maxEntries = Math.max(1, fallbackMaxEntriesPerSession);
        synchronized (localFallback) {
            ArrayDeque<ChatHistoryEntry> deque = localFallback.get(sessionId);
            if (deque == null) {
                deque = new ArrayDeque<>();
                localFallback.put(sessionId, deque);
            }
            deque.addLast(entry);
            while (deque.size() > maxEntries) {
                deque.pollFirst();
            }
            while (localFallback.size() > maxSessions) {
                Iterator<String> it = localFallback.keySet().iterator();
                if (!it.hasNext()) {
                    break;
                }
                it.next();
                it.remove();
            }
        }
    }
}
