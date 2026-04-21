package cn.net.susan.sra.enums;

/**
 * 对话路由类型（第一层粗分）。
 *
 * <p>用于将用户输入先做“粗粒度分类”，把请求分流到不同的处理链路：
 * <ul>
 *   <li>{@link #WORKFLOW}：流程类（Graph 工作流），强调可控与状态机推进，例如：下单/售后/评价/改地址。</li>
 *   <li>{@link #TOOL}：工具类（确定性指令），例如：查看购物车、取消订单、确认收货等。</li>
 *   <li>{@link #RECOMMENDATION}：推荐类（商品推荐/选购建议），通常需要召回候选并生成结构化推荐结果。</li>
 *   <li>{@link #CHAT}：闲聊类（开放域对话），由大模型对话链路兜底。</li>
 * </ul>
 *
 * <p>注意：该枚举只代表第一层路由的“入口类型”。当路由为 {@link #WORKFLOW} 时，
 * 仍需在工作流内部进行第二层细分（流程类型判定 + slot filling + Graph 节点路由）。
 */
public enum RouteType {
    /**
     * 流程类请求，进入 Graph 工作流链路。
     */
    WORKFLOW,

    /**
     * 工具类请求，进入确定性工具链路（不走 Graph）。
     */
    TOOL,

    /**
     * 推荐类请求，进入商品推荐链路。
     */
    RECOMMENDATION,

    /**
     * 闲聊类请求，进入对话链路（必要时可做规则兜底启动工作流）。
     */
    CHAT
}

