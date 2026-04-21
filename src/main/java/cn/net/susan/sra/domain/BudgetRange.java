package cn.net.susan.sra.domain;

/**
 * 用户预算偏好（人民币，元）。
 *
 * <p>该对象用于从自然语言中抽取“预算区间/上限”等偏好信息，并写入会话状态，
 * 供后续推荐与对话链路使用（例如：推荐时过滤价格范围、生成更贴合的推荐文案）。</p>
 *
 * <p>约定：
 * <ul>
 *   <li>minYuan/maxYuan 均允许为空：表示只识别到单侧约束（例如“预算 3000 以内”只有 maxYuan）。</li>
 *   <li>单位固定为“元”：解析“1万以内”等表达时，上层会换算为 10000 元。</li>
 * </ul>
 *
 * @param minYuan 预算下限（元，可为空）
 * @param maxYuan 预算上限（元，可为空）
 */
public record BudgetRange(Integer minYuan, Integer maxYuan) {
}

