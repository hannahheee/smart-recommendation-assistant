package cn.net.susan.sra.domain;

import cn.net.susan.sra.enums.RouteType;

/**
 * 第一层路由决策结果。
 *
 * <p>该决策用于回答两个问题：
 * <ul>
 *   <li>应该走哪条链路：{@link RouteType}</li>
 *   <li>这次路由是否“足够确定”：通过 {@link #ambiguous()} 标记歧义/不确定性</li>
 * </ul>
 *
 * <p>字段含义：
 * <ul>
 *   <li>{@link #topScore()}：与最佳路由原型 centroid 的相似度（cosine），范围通常在 [-1,1]。</li>
 *   <li>{@link #secondScore()}：与次佳路由原型 centroid 的相似度，用于计算 top/second margin。</li>
 *   <li>{@link #ambiguous()}：当 topScore 低于阈值或 top-second 差值过小时置为 true；上层应回退到 CHAT 兜底。</li>
 * </ul>
 *
 * <p>设计目的：用低成本的 embedding 路由实现“先粗分再细分”，同时通过歧义兜底避免误触发流程/工具。
 *
 * @param routeType   第一层路由类型
 * @param topScore    最佳相似度
 * @param secondScore 次佳相似度
 * @param ambiguous  是否歧义/不确定
 */
public record RouteDecision(RouteType routeType, double topScore, double secondScore, boolean ambiguous) {
}

