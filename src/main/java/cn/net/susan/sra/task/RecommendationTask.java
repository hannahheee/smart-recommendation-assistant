package cn.net.susan.sra.task;

import cn.net.susan.sra.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 推荐数据刷新定时任务
 * 定期生成推荐结果并写入Redis缓存
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class RecommendationTask {

    private final RecommendationService recommendationService;

    /**
     * 每30分钟刷新一次“每日精选”缓存
     * cron: 0 0/30 * * * ?
     */
    @Scheduled(cron = "${sra.task.refresh-daily-picks.cron:0 0/30 * * * ?}")
    public void refreshDailyPicks() {
        log.info("开始执行定时任务：刷新每日精选缓存...");
        try {
            recommendationService.refreshDailyPicksCache();
        } catch (Exception e) {
            log.error("定时任务执行异常：刷新每日精选缓存失败", e);
        }
    }

    /**
     * 每30分钟刷新一次“猜你喜欢”缓存 (示例：仅刷新ID为1的用户)
     * 在生产环境中，这里应该遍历活跃用户列表进行批量预计算
     */
    @Scheduled(cron = "${sra.task.refresh-personalized.cron:0 0/30 * * * ?}")
    public void refreshPersonalizedRecommendations() {
        // 演示目的：只预计算 ID=1 的用户
        Long demoUserId = 1L;
        log.info("开始执行定时任务：刷新用户(ID={})个性化推荐缓存...", demoUserId);
        try {
            recommendationService.refreshPersonalizedCache(demoUserId);
        } catch (Exception e) {
            log.error("定时任务执行异常：刷新个性化推荐缓存失败", e);
        }
    }
}
