package cn.net.susan.sra.task;

import cn.net.susan.sra.service.ProductIngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 数据同步定时任务
 * 定期从商品服务拉取最新商品数据并更新到向量数据库
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class DataSyncTask {

    private final ProductIngestionService productIngestionService;

    /**
     * 每天凌晨2点执行全量同步
     * cron表达式: 秒 分 时 日 月 周
     */
    @Scheduled(cron = "${sra.task.sync-products.cron:0 0 2 * * ?}")
    public void syncProducts() {
        log.info("定时任务触发：开始同步商品数据...");
        try {
            productIngestionService.ingestProducts();
        } catch (Exception e) {
            log.error("定时任务执行异常：商品数据同步失败", e);
        }
    }
}
