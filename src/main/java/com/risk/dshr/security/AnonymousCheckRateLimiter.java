package com.risk.dshr.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 匿名组合检查固定窗口限流器。
 *
 * 当前实现为单 JVM 内存限流，适用于单实例部署。
 * 多实例部署必须替换为 Redis 等共享存储实现。
 */
@Component
public class AnonymousCheckRateLimiter {

    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private final int maxRequests;

    private final long windowMillis;

    private final Map<String, WindowCounter> counters =
            new LinkedHashMap<>();

    private long invocationCount;

    public AnonymousCheckRateLimiter(
            @Value("${app.compatibility.anonymous-rate-limit.max-requests:10}")
            int maxRequests,
            @Value("${app.compatibility.anonymous-rate-limit.window-seconds:60}")
            long windowSeconds
    ) {
        if (maxRequests <= 0) {
            throw new IllegalArgumentException(
                    "匿名组合检查限流次数必须大于 0"
            );
        }

        if (windowSeconds <= 0) {
            throw new IllegalArgumentException(
                    "匿名组合检查限流窗口必须大于 0 秒"
            );
        }

        this.maxRequests = maxRequests;
        this.windowMillis = Math.multiplyExact(
                windowSeconds,
                1_000L
        );
    }

    /**
     * 判断指定来源地址是否允许执行一次匿名检查。
     *
     * @param clientIp Servlet 容器观察到的远端地址
     * @return true 表示允许，false 表示限流或容量保护拒绝
     */
    public synchronized boolean isAllowed(String clientIp) {
        long now = System.currentTimeMillis();

        invocationCount++;

        if (invocationCount % 256 == 0) {
            removeExpiredCounters(now);
        }

        String key = normalizeClientIp(clientIp);

        WindowCounter counter = counters.get(key);

        if (counter == null) {
            if (counters.size() >= MAX_TRACKED_CLIENTS) {
                removeExpiredCounters(now);
            }

            /*
             * 清理后仍然满载时拒绝新来源。
             * 不通过淘汰有效计数器给新来源重置额度。
             */
            if (counters.size() >= MAX_TRACKED_CLIENTS) {
                return false;
            }

            counters.put(
                    key,
                    new WindowCounter(now, 1)
            );

            return true;
        }

        if (now - counter.windowStartMillis() >= windowMillis
                || now < counter.windowStartMillis()) {

            counters.put(
                    key,
                    new WindowCounter(now, 1)
            );

            return true;
        }

        if (counter.requestCount() >= maxRequests) {
            return false;
        }

        counters.put(
                key,
                new WindowCounter(
                        counter.windowStartMillis(),
                        counter.requestCount() + 1
                )
        );

        return true;
    }

    private String normalizeClientIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "unknown";
        }

        return clientIp.trim();
    }

    private void removeExpiredCounters(long now) {
        Iterator<Map.Entry<String, WindowCounter>> iterator =
                counters.entrySet().iterator();

        while (iterator.hasNext()) {
            WindowCounter counter = iterator.next().getValue();

            if (now - counter.windowStartMillis() >= windowMillis
                    || now < counter.windowStartMillis()) {
                iterator.remove();
            }
        }
    }

    private record WindowCounter(
            long windowStartMillis,
            int requestCount
    ) {
    }
}