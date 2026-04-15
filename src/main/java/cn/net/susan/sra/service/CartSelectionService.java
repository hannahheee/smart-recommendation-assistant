package cn.net.susan.sra.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 购物车勾选状态服务（Redis 版）。
 *
 * <p>职责：保存/读取/清除“当前用户已勾选的购物车条目ID”，用于跨请求下单流程。
 * 数据按用户维度写入 Redis，并通过 TTL 自动过期，满足多实例部署的一致性要求。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CartSelectionService {

    private static final String SELECTION_KEY_PREFIX = "sra:cart:selection:";
    private static final int DEFAULT_MAX_SELECTION_SIZE = 200;

    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${sra.cart.selection.ttl-minutes:30}")
    private long selectionTtlMinutes;

    @Value("${sra.cart.selection.max-items:200}")
    private int maxSelectionItems;

    /**
     * 保存用户勾选状态。
     *
     * @param userId      用户ID
     * @param cartItemIds 购物车条目ID列表
     */
    public void saveSelection(Long userId, List<String> cartItemIds) {
        if (userId == null) {
            return;
        }
        List<String> ids = normalizeIds(cartItemIds);
        String key = buildSelectionKey(userId);
        try {
            if (ids.isEmpty()) {
                redisTemplate.delete(key);
                return;
            }
            long ttl = selectionTtlMinutes > 0 ? selectionTtlMinutes : 30;
            redisTemplate.opsForValue().set(key, ids, java.time.Duration.ofMinutes(ttl));
        } catch (Exception e) {
            log.error("cart.selection.save.failed, userId={}, size={}", userId, ids.size(), e);
            throw new IllegalStateException("保存购物车勾选状态失败", e);
        }
    }

    /**
     * 获取用户勾选状态。
     *
     * @param userId 用户ID
     * @return 勾选条目ID列表（无数据时返回空列表）
     */
    public List<String> getSelection(Long userId) {
        if (userId == null) {
            return List.of();
        }
        String key = buildSelectionKey(userId);
        try {
            Object data = redisTemplate.opsForValue().get(key);
            if (!(data instanceof List<?> rawList)) {
                return List.of();
            }
            List<String> normalized = normalizeIds(rawList.stream().map(String::valueOf).toList());
            return normalized.isEmpty() ? List.of() : normalized;
        } catch (Exception e) {
            log.error("cart.selection.get.failed, userId={}", userId, e);
            return List.of();
        }
    }

    /**
     * 清除用户勾选状态。
     *
     * @param userId 用户ID
     */
    public void clearSelection(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            redisTemplate.delete(buildSelectionKey(userId));
        } catch (Exception e) {
            log.warn("cart.selection.clear.failed, userId={}", userId, e);
        }
    }

    private List<String> normalizeIds(List<?> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        int limit = maxSelectionItems > 0 ? maxSelectionItems : DEFAULT_MAX_SELECTION_SIZE;
        Set<String> uniqueIds = new LinkedHashSet<>();
        for (Object item : raw) {
            String s = item == null ? null : String.valueOf(item);
            if (s == null) {
                continue;
            }
            String v = s.trim();
            if (v.isEmpty()) {
                continue;
            }
            uniqueIds.add(v);
            if (uniqueIds.size() >= limit) {
                break;
            }
        }
        if (uniqueIds.isEmpty()) {
            return List.of();
        }
        return List.copyOf(new ArrayList<>(uniqueIds));
    }

    private String buildSelectionKey(Long userId) {
        return SELECTION_KEY_PREFIX + userId;
    }
}
