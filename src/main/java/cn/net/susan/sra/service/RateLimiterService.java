package cn.net.susan.sra.service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
/**
 * 业务服务：RateLimiterService
 */
public class RateLimiterService {
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final int capacityPerMinute;

/**
 * 执行 RateLimiterService
 */
    public RateLimiterService() {
        this(10);
    }

/**
 * 执行 RateLimiterService
 *
 * @param capacityPerMinute 参数
 */
    public RateLimiterService(int capacityPerMinute) {
        this.capacityPerMinute = capacityPerMinute;
    }

/**
 * 执行 allow
 *
 * @param key 参数
 * @return 返回值
 */
    public boolean allow(String key) {
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(capacityPerMinute, Instant.now().getEpochSecond()));
        long nowSec = Instant.now().getEpochSecond();
        if (nowSec - bucket.windowStartSec >= 60) {
            bucket.windowStartSec = nowSec;
            bucket.tokens = capacityPerMinute;
        }
        if (bucket.tokens > 0) {
            bucket.tokens--;
            return true;
        }
        return false;
    }

    private static class Bucket {
        int tokens;
        long windowStartSec;

        Bucket(int tokens, long windowStartSec) {
            this.tokens = tokens;
            this.windowStartSec = windowStartSec;
        }
    }
}
