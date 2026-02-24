package cn.net.susan.sra.web;

import cn.net.susan.sra.service.ProductIngestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端API控制器
 * 提供数据同步、系统配置等管理功能
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ProductIngestionService productIngestionService;

    /**
     * 触发商品数据全量同步
     * 异步执行：从商品服务拉取数据并重建向量索引
     *
     * @return 响应状态
     */
    @PostMapping("/ingest")
    public ResponseEntity<String> ingest() {
        productIngestionService.ingestProducts();
        return ResponseEntity.ok("Ingestion started");
    }
}
