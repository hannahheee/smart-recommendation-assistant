package cn.net.susan.sra.workflow;

import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * 仓储：工单（MongoDB）。
 *
 * <p>用于承接“对话流程中需要落地，但暂无上游接口直接支持”的场景，
 * 例如：改地址需要人工/异步处理时，可生成工单并在后台处理。
 */
public interface WorkOrderRepository extends MongoRepository<WorkOrderDocument, String> {
}
