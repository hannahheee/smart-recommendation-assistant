package cn.net.susan.sra.workflow;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 工作流处理结果。
 *
 * <p>用于对话编排层在命中工作流时返回：
 * - answer：面向用户的回复内容；
 * - includeCart：是否需要在响应中附带购物车快照（用于下单/校验类节点）。
 */
@Data
@AllArgsConstructor
public class WorkflowChatResult {
    private String answer;
    private boolean includeCart;
}
