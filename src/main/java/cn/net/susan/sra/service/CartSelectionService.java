package cn.net.susan.sra.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.stereotype.Service;

@Service
/**
 * 业务服务：CartSelectionService
 */
public class CartSelectionService {

    private static final long SELECTION_TTL_MS = 30 * 60 * 1000L;

    private final ConcurrentMap<Long, Selection> selections = new ConcurrentHashMap<>();

    /**
     * 执行 saveSelection
     *
     * @param userId      参数
     * @param cartItemIds 参数
     */
    public void saveSelection(Long userId, List<String> cartItemIds) {
        if (userId == null) {
            return;
        }
        List<String> ids = normalizeIds(cartItemIds);
        selections.put(userId, new Selection(ids, System.currentTimeMillis()));
    }

    /**
     * 获取 Selection
     *
     * @param userId 参数
     * @return 返回值
     */
    public List<String> getSelection(Long userId) {
        if (userId == null) {
            return List.of();
        }
        Selection sel = selections.get(userId);
        if (sel == null) {
            return List.of();
        }
        if (isExpired(sel)) {
            selections.remove(userId);
            return List.of();
        }
        return sel.cartItemIds;
    }

    /**
     * 执行 clearSelection
     *
     * @param userId 参数
     */
    public void clearSelection(Long userId) {
        if (userId == null) {
            return;
        }
        selections.remove(userId);
    }

    private boolean isExpired(Selection sel) {
        long now = System.currentTimeMillis();
        return sel.savedAtMs <= 0 || now - sel.savedAtMs > SELECTION_TTL_MS;
    }

    private List<String> normalizeIds(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String s : raw) {
            if (s == null) {
                continue;
            }
            String v = s.trim();
            if (v.isEmpty()) {
                continue;
            }
            out.add(v);
        }
        if (out.isEmpty()) {
            return List.of();
        }
        return Collections.unmodifiableList(out);
    }

    private static class Selection {
        private final List<String> cartItemIds;
        private final long savedAtMs;

        private Selection(List<String> cartItemIds, long savedAtMs) {
            this.cartItemIds = Objects.requireNonNullElse(cartItemIds, List.of());
            this.savedAtMs = savedAtMs;
        }
    }
}

