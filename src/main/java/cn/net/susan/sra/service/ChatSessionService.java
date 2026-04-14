package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.domain.ChatSessionInfo;
import cn.net.susan.sra.memory.ChatHistoryEntryRepository;
import cn.net.susan.sra.memory.ChatSessionDocument;
import cn.net.susan.sra.memory.ChatSessionRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import cn.net.susan.sra.user.UserContextHolder;
import org.springframework.stereotype.Service;

/**
 * 会话服务：ChatSessionService
 *
 * <p>负责管理“对话会话”的元数据与运行态所需的轻量状态（例如消息计数、最近一次推荐商品列表）。</p>
 *
 * <p>数据存储：</p>
 * <ul>
 *   <li>会话元数据持久化到 MongoDB 集合 chat_sessions（{@link ChatSessionDocument}）。</li>
 *   <li>会话历史由 {@link ChatHistoryEntryRepository} 按 sessionId 进行存储与清理。</li>
 * </ul>
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li>会话标题支持默认值与自动命名（首条用户输入自动改名）。</li>
 *   <li>deleteSession 会联动清理会话历史，避免遗留脏数据。</li>
 *   <li>touch 用于在每次写入历史时同步刷新 updatedAt/lastMessageAt，支撑会话列表排序。</li>
 * </ul>
 */
@Service
public class ChatSessionService {

    private static final int MAX_TITLE_LEN = 30;
    private static final DateTimeFormatter DEFAULT_TITLE_TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.CHINA)
            .withZone(ZoneId.systemDefault());

    private final ChatSessionRepository repository;
    private final ChatHistoryEntryRepository historyRepository;

    public ChatSessionService(ChatSessionRepository repository, ChatHistoryEntryRepository historyRepository) {
        this.repository = repository;
        this.historyRepository = historyRepository;
    }

    /**
     * 创建新会话（基于当前登录用户）。
     *
     * @return 新建的会话领域对象（包含 sessionId、createdAt、messageCount、lastRecommendedProducts）
     */
    public ChatSession createSession() {
        Instant now = Instant.now();
        String sessionId = UUID.randomUUID().toString();
        String userId = UserContextHolder.getUserIdString();
        ChatSessionDocument doc = newSessionDocument(sessionId, userId, null, now);
        repository.save(doc);
        return toDomain(doc);
    }

    /**
     * 以指定 sessionId 创建会话（仅在会话不存在时创建）。
     *
     * <p>用途：当服务端发现 sessionId 相关历史存在，但会话元数据缺失时用于兜底创建。</p>
     *
     * @param sessionId 会话ID
     */
    public void createSessionWithId(String sessionId) {
        String sid = sessionId != null ? sessionId.trim() : "";
        if (sid.isBlank()) {
            return;
        }
        if (repository.existsById(sid)) {
            return;
        }
        Instant now = Instant.now();
        String userId = UserContextHolder.getUserIdString();
        repository.save(newSessionDocument(sid, userId, null, now));
    }

    /**
     * 按 sessionId 查找会话。
     *
     * @param sessionId 会话ID
     * @return 找到则返回会话领域对象；否则返回 {@link Optional#empty()}
     */
    public Optional<ChatSession> findSession(String sessionId) {
        String sid = sessionId != null ? sessionId.trim() : "";
        if (sid.isBlank()) {
            return Optional.empty();
        }
        return repository.findById(sid).map(this::toDomain);
    }

    /**
     * 会话消息计数 +1，用于会话内行为统计与调试。
     *
     * @param sessionId 会话ID
     */
    public void increaseCount(String sessionId) {
        String sid = sessionId != null ? sessionId.trim() : "";
        if (sid.isBlank()) {
            return;
        }
        repository.findById(sid).ifPresent(doc -> {
            doc.setMessageCount(doc.getMessageCount() + 1);
            doc.setUpdatedAt(Instant.now());
            repository.save(doc);
        });
    }

    /**
     * 更新“最近一次推荐商品”快照（用于解析“第一个/第二个商品”等指代）。
     *
     * @param sessionId 会话ID
     * @param products  最近推荐商品列表（可为空；为空时会被当作空列表保存）
     */
    public void updateLastRecommendedProducts(String sessionId, List<ChatRecommendedProduct> products) {
        String sid = sessionId != null ? sessionId.trim() : "";
        if (sid.isBlank()) {
            return;
        }
        List<ChatRecommendedProduct> safe = products == null ? Collections.emptyList() : new ArrayList<>(products);
        repository.findById(sid).ifPresent(doc -> {
            doc.setLastRecommendedProducts(safe);
            doc.setUpdatedAt(Instant.now());
            repository.save(doc);
        });
    }

    public void updateBudgetPreference(String sessionId, Integer budgetMinYuan, Integer budgetMaxYuan) {
        String sid = sessionId != null ? sessionId.trim() : "";
        if (sid.isBlank()) {
            return;
        }
        if (budgetMinYuan == null && budgetMaxYuan == null) {
            return;
        }
        Integer min = budgetMinYuan;
        Integer max = budgetMaxYuan;
        if (min != null && max != null && min > max) {
            min = budgetMaxYuan;
            max = budgetMinYuan;
        }
        Integer finalMin = min;
        Integer finalMax = max;
        repository.findById(sid).ifPresent(doc -> {
            if (finalMin != null) {
                doc.setBudgetMinYuan(finalMin);
            }
            if (finalMax != null) {
                doc.setBudgetMaxYuan(finalMax);
            }
            doc.setUpdatedAt(Instant.now());
            repository.save(doc);
        });
    }

    /**
     * 查询用户的会话列表（按 updatedAt 倒序）。
     *
     * @param userId 用户ID
     * @return 会话摘要列表
     */
    public List<ChatSessionInfo> listSessionInfos(String userId) {
        String uid = userId != null ? userId.trim() : "";
        if (uid.isBlank()) {
            return Collections.emptyList();
        }
        List<ChatSessionDocument> docs = repository.findByUserIdOrderByUpdatedAtDesc(uid);
        if (docs == null || docs.isEmpty()) {
            return Collections.emptyList();
        }
        List<ChatSessionInfo> result = new ArrayList<>(docs.size());
        for (ChatSessionDocument doc : docs) {
            if (doc == null) {
                continue;
            }
            ChatSessionInfo info = new ChatSessionInfo();
            info.setSessionId(doc.getId());
            info.setTitle(doc.getTitle());
            info.setCreatedAt(doc.getCreatedAt());
            info.setUpdatedAt(doc.getUpdatedAt());
            info.setLastMessageAt(doc.getLastMessageAt());
            result.add(info);
        }
        return result;
    }

    /**
     * 创建会话（显式指定用户与标题），用于外部接口创建会话。
     *
     * @param userId 用户ID
     * @param title  标题（可为空；为空时生成默认“新会话 MM-dd HH:mm”）
     * @return 保存后的会话文档
     */
    public ChatSessionDocument createSession(String userId, String title) {
        String uid = userId != null ? userId.trim() : "";
        if (uid.isBlank()) {
            throw new IllegalArgumentException("INVALID_USER_ID");
        }
        Instant now = Instant.now();
        ChatSessionDocument doc = newSessionDocument(UUID.randomUUID().toString(), uid, title, now);
        return repository.save(doc);
    }

    /**
     * 重命名会话（仅允许重命名自己的会话）。
     *
     * @param userId    用户ID
     * @param sessionId 会话ID
     * @param title     新标题（为空时会生成默认“新会话 MM-dd HH:mm”）
     * @return 更新成功则返回更新后的文档，否则返回 empty
     */
    public Optional<ChatSessionDocument> renameSession(String userId, String sessionId, String title) {
        String uid = userId != null ? userId.trim() : "";
        String sid = sessionId != null ? sessionId.trim() : "";
        if (uid.isBlank() || sid.isBlank()) {
            return Optional.empty();
        }
        Optional<ChatSessionDocument> existing = repository.findByIdAndUserId(sid, uid);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        ChatSessionDocument doc = existing.get();
        Instant now = Instant.now();
        doc.setTitle(normalizeTitle(title, now));
        doc.setUpdatedAt(now);
        return Optional.of(repository.save(doc));
    }

    /**
     * 将默认标题自动改为首条用户输入的前 30 字（合并空白）。
     *
     * <p>仅当会话标题仍为默认值（空或以“新会话”开头）时触发，避免覆盖用户手动设置的标题。</p>
     *
     * @param userId        用户ID
     * @param sessionId     会话ID
     * @param firstUserText 首条用户输入
     * @return 更新成功则返回更新后的文档，否则返回 empty
     */
    public Optional<ChatSessionDocument> autoTitleIfDefault(String userId, String sessionId, String firstUserText) {
        String uid = userId != null ? userId.trim() : "";
        String sid = sessionId != null ? sessionId.trim() : "";
        if (uid.isBlank() || sid.isBlank()) {
            return Optional.empty();
        }
        String text = firstUserText == null ? "" : firstUserText.replaceAll("\\s+", " ").trim();
        if (text.isBlank()) {
            return Optional.empty();
        }
        Optional<ChatSessionDocument> existing = repository.findByIdAndUserId(sid, uid);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        ChatSessionDocument doc = existing.get();
        String title = doc.getTitle() != null ? doc.getTitle().trim() : "";
        if (!title.isBlank() && !title.startsWith("新会话")) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        doc.setTitle(normalizeTitle(text, now));
        doc.setUpdatedAt(now);
        return Optional.of(repository.save(doc));
    }

    /**
     * 删除会话（仅允许删除自己的会话），并联动删除该会话下的历史记录。
     *
     * @param userId    用户ID
     * @param sessionId 会话ID
     * @return 是否删除成功
     */
    public boolean deleteSession(String userId, String sessionId) {
        String uid = userId != null ? userId.trim() : "";
        String sid = sessionId != null ? sessionId.trim() : "";
        if (uid.isBlank() || sid.isBlank()) {
            return false;
        }
        Optional<ChatSessionDocument> existing = repository.findByIdAndUserId(sid, uid);
        if (existing.isEmpty()) {
            return false;
        }
        repository.delete(existing.get());
        historyRepository.deleteBySessionId(sid);
        return true;
    }

    /**
     * 刷新会话的时间戳字段，用于会话列表排序与“最近更新”展示。
     *
     * <p>若会话不存在，则会自动创建基础会话文档（id=userId/sessionId 组合校验）。</p>
     *
     * @param userId        用户ID
     * @param sessionId     会话ID
     * @param lastMessageAt 本次消息时间（可为空；为空时会在需要时回填 now）
     */
    public void touch(String userId, String sessionId, Instant lastMessageAt) {
        String uid = userId != null ? userId.trim() : "";
        String sid = sessionId != null ? sessionId.trim() : "";
        if (uid.isBlank() || sid.isBlank()) {
            return;
        }
        Instant now = Instant.now();
        ChatSessionDocument doc = repository.findByIdAndUserId(sid, uid).orElseGet(() -> {
            return newSessionDocument(sid, uid, null, now);
        });
        doc.setUpdatedAt(now);
        if (lastMessageAt != null) {
            doc.setLastMessageAt(lastMessageAt);
        } else if (doc.getLastMessageAt() == null) {
            doc.setLastMessageAt(now);
        }
        repository.save(doc);
    }

    /**
     * 规范化会话标题：
     * <ul>
     *   <li>空标题：生成默认“新会话 MM-dd HH:mm”</li>
     *   <li>超长标题：截断到 30 字</li>
     * </ul>
     *
     * @param title 原始标题
     * @param now   当前时间（用于生成默认标题）
     * @return 规范化后的标题
     */
    private String normalizeTitle(String title, Instant now) {
        String trimmed = title != null ? title.trim() : "";
        if (trimmed.isBlank()) {
            return "新会话 " + DEFAULT_TITLE_TIME.format(now);
        }
        if (trimmed.length() > MAX_TITLE_LEN) {
            return trimmed.substring(0, MAX_TITLE_LEN);
        }
        return trimmed;
    }

    /**
     * 构造一个初始化完成的会话文档（未落库）。
     *
     * @param sessionId 会话ID
     * @param userId    用户ID
     * @param title     标题（可为空）
     * @param now       当前时间
     * @return 会话文档
     */
    private ChatSessionDocument newSessionDocument(String sessionId, String userId, String title, Instant now) {
        ChatSessionDocument doc = new ChatSessionDocument();
        doc.setId(sessionId);
        doc.setUserId(userId);
        doc.setTitle(normalizeTitle(title, now));
        doc.setCreatedAt(now);
        doc.setUpdatedAt(now);
        doc.setLastMessageAt(null);
        doc.setMessageCount(0);
        doc.setLastRecommendedProducts(Collections.emptyList());
        doc.setBudgetMinYuan(null);
        doc.setBudgetMaxYuan(null);
        return doc;
    }

    /**
     * 文档对象转领域对象（对外暴露给编排层使用）。
     *
     * @param doc 会话文档
     * @return 领域对象
     */
    private ChatSession toDomain(ChatSessionDocument doc) {
        ChatSession session = new ChatSession();
        session.setSessionId(doc.getId());
        session.setCreatedAt(doc.getCreatedAt());
        session.setMessageCount(doc.getMessageCount());
        session.setLastRecommendedProducts(doc.getLastRecommendedProducts() == null ? Collections.emptyList() : doc.getLastRecommendedProducts());
        session.setBudgetMinYuan(doc.getBudgetMinYuan());
        session.setBudgetMaxYuan(doc.getBudgetMaxYuan());
        return session;
    }
}
