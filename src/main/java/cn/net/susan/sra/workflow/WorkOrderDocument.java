package cn.net.susan.sra.workflow;

import java.time.Instant;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Mongo 文档：工单。
 *
 * <p>用于承接“对话工作流中的业务动作”，当上游系统暂不支持同步接口或需要人工介入时，
 * 可通过工单沉淀请求信息并交由后台/运营处理。
 */
@Document("work_orders")
@Data
public class WorkOrderDocument {

    @Id
    private String id;

    @Indexed
    private Long userId;

    @Indexed
    private String sessionId;

    @Indexed
    private WorkOrderType type;

    @Indexed
    private WorkOrderStatus status;

    private String orderCode;

    private String payload;

    private Instant createdAt;

    @Indexed
    private Instant updatedAt;
}
