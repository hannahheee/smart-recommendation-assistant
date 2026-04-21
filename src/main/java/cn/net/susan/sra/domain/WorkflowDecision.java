package cn.net.susan.sra.domain;

import cn.net.susan.sra.workflow.ConversationWorkflowType;

/**
 * 第二层（流程类内部）工作流类型决策结果。
 *
 * <p>当第一层路由命中“流程类”后，系统需要进一步判定具体流程类型，
 * 以便启动/续跑对应的 Graph 工作流：
 * <ul>
 *   <li>下单（ORDER_CHECKOUT）</li>
 *   <li>售后（AFTER_SALE）</li>
 *   <li>评价（REVIEW）</li>
 *   <li>改地址（ADDRESS_CHANGE）</li>
 * </ul>
 *
 * <p>该决策本身不负责“流程是否能启动”。最终启动/续跑由工作流服务决定（会结合当前会话状态、规则触发与 slot filling）。</p>
 *
 * <p>字段含义：
 * <ul>
 *   <li>{@link #type()}：判定出的流程类型；若歧义/不确定，可为 null。</li>
 *   <li>{@link #topScore()} / {@link #secondScore()}：与流程类型原型 centroid 的相似度，用于可观测与歧义判断。</li>
 *   <li>{@link #ambiguous()}：歧义标记；上层通常不直接以该结果启动流程，而交给工作流服务再做规则兜底。</li>
 * </ul>
 *
 * @param type        工作流类型（可为空）
 * @param topScore    最佳相似度
 * @param secondScore 次佳相似度
 * @param ambiguous  是否歧义/不确定
 */
public record WorkflowDecision(ConversationWorkflowType type, double topScore, double secondScore, boolean ambiguous) {
}

