package cn.net.susan.sra.service;

import cn.net.susan.sra.config.IntentRouterProperties;
import cn.net.susan.sra.domain.ChatRequest;
import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.domain.BudgetRange;
import cn.net.susan.sra.domain.ProductRecommendationItem;
import cn.net.susan.sra.domain.RecommendationRequest;
import cn.net.susan.sra.domain.RecommendationResponse;
import cn.net.susan.sra.domain.RouteDecision;
import cn.net.susan.sra.domain.SendMessageResponse;
import cn.net.susan.sra.domain.WorkflowDecision;
import cn.net.susan.sra.enums.RouteType;
import cn.net.susan.sra.util.AssertUtil;
import cn.net.susan.sra.workflow.ConversationWorkflowService;
import cn.net.susan.sra.workflow.ConversationWorkflowType;
import cn.net.susan.sra.workflow.WorkflowChatResult;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.http.HttpStatus;

/**
 * 智能助手编排 服务层
 *
 * <p>职责：作为“对话入口”的总控编排层，统一完成：
 * <ul>
 *   <li>会话校验与限流：防止无效会话、恶意刷接口导致下游压力;</li>
 *   <li>双层路由（Two-stage Routing）：先粗分，再细分;</li>
 *   <li>流程/工具/推荐/闲聊四类链路的调度与兜底;</li>
 *   <li>输出聚合：将回答文本、推荐商品、购物车快照等整合为一个响应对象;</li>
 *   <li>可观测性：输出结构化日志字段，便于线上排查路由与决策问题。</li>
 * </ul>
 *
 * <p><b>双层路由设计</b>
 * <ol>
 *   <li><b>第一层：轻量语义路由</b>（Embedding + 原型向量 centroid + cosine）
 *       将用户输入粗分为：流程类（WORKFLOW）/工具类（TOOL）/推荐类（RECOMMENDATION）/闲聊类（CHAT）。</li>
 *   <li><b>第二层：流程类内部路由</b>（分类 + 抽取 + 路由，即 slot filling）
 *       当第一层命中 WORKFLOW 后，进一步判定具体流程类型（下单/售后/评价/改地址），并进入 Graph 中的 DISPATCH 节点，
 *       在该节点对关键信息进行抽取（订单号、原因、评分、地址、选中条目等），再路由到对应的业务节点。</li>
 * </ol>
 *
 * <p><b>兜底策略</b>
 * <ul>
 *   <li>第一层语义路由低置信度/歧义时回退到 CHAT，避免误触发流程或工具;</li>
 *   <li>若在 CHAT 分支发现可启动流程，会进行一次“规则兜底启动”（workflow_started_by_rules）。</li>
 * </ul>
 *
 * @author 苏三 该项目是知识星球：java突击队 的内部项目
 * @date 2026-03-24
 */
@Slf4j
public class AssistantOrchestratorService {

    /**
     * 智能助手编排服务
     * 负责会话校验、限流、智能对话、商品推荐与购物车意图处理的统一编排
     */
    private final ShoppingAssistantService shoppingAssistantService;
    private final RecommendationService recommendationService;
    private final ChatSessionService chatSessionService;
    private final RateLimiterService rateLimiterService;
    private final CartService cartService;
    private final MemoryService memoryService;
    private final ConversationWorkflowService conversationWorkflowService;
    private final EmbeddingModel embeddingModel;
    private final IntentRouterProperties intentRouterProperties;

    public AssistantOrchestratorService(ShoppingAssistantService shoppingAssistantService,
                                        RecommendationService recommendationService,
                                        ChatSessionService chatSessionService,
                                        RateLimiterService rateLimiterService,
                                        CartService cartService,
                                        MemoryService memoryService,
                                        ConversationWorkflowService conversationWorkflowService,
                                        EmbeddingModel embeddingModel,
                                        IntentRouterProperties intentRouterProperties) {
        this.shoppingAssistantService = shoppingAssistantService;
        this.recommendationService = recommendationService;
        this.chatSessionService = chatSessionService;
        this.rateLimiterService = rateLimiterService;
        this.cartService = cartService;
        this.memoryService = memoryService;
        this.conversationWorkflowService = conversationWorkflowService;
        this.embeddingModel = embeddingModel;
        this.intentRouterProperties = intentRouterProperties;
    }

    private static final List<String> DEFAULT_SUGGESTIONS = List.of(
            "性价比高的降噪耳机",
            "适合新手的机械键盘",
            "300元以内的护肤礼盒"
    );

    private static final Long DEMO_USER_ID = 1L;
    private static final Pattern CART_QUERY_INTENT = Pattern.compile(".*(查看|看看|查询|展示|显示).*(购物车).*|.*(购物车).*(查看|看看|查询|展示|显示).*");
    private static final Pattern CART_ADD_INTENT = Pattern.compile(".*(买|购买|下单|加入|添加|放入|加到).*(第|商品|购物车).*|.*(第\\s*\\d+|第一个|第二个|第三个|第\\s*[0-9一二三四五六七八九十]+个).*");
    private static final Pattern CART_UPDATE_INTENT = Pattern.compile(".*(改|修改|调整|变更|设为|设置).*(数量|件|个|份).*|.*(数量).*(改|修改|调整|变更|设为|设置).*");
    private static final Pattern CART_DELETE_INTENT = Pattern.compile(".*(删除|移除|去掉|清除|清空).*(购物车|商品|第|条目|ID|id).*|.*(购物车).*(清空).*");
    private static final Pattern ORDER_QUERY_INTENT = Pattern.compile(".*(查看|看看|查询|展示|显示).*(订单).*|.*(订单).*(查看|看看|查询|展示|显示).*");
    private static final Pattern ORDER_SUBMIT_INTENT = Pattern.compile(".*(下单|提交订单|结算).*(购物车|已选|选中|勾选).*|.*(购物车|已选|选中|勾选).*(下单|提交订单|结算).*");
    private static final Pattern ORDER_CANCEL_INTENT = Pattern.compile(".*(取消|撤销|关闭).*(订单).*|.*(订单).*(取消|撤销|关闭).*");
    private static final Pattern ORDER_RECEIVE_INTENT = Pattern.compile(".*(确认收货|收货|签收).*");
    private static final Pattern ORDER_AFTER_SALE_INTENT = Pattern.compile(".*(退货|退款|售后|申请售后|申请退货|申请退款).*");
    private static final Pattern WORKFLOW_REVIEW_INTENT = Pattern.compile(".*(评价|评论|打分|评分|好评|差评|五星|匿名评价).*");
    private static final Pattern WORKFLOW_ADDRESS_INTENT = Pattern.compile(".*(改地址|修改地址|收货地址|改收货|地址写错|收货信息).*");
    private static final Pattern WORKFLOW_ORDER_CHECKOUT_INTENT = Pattern.compile(".*(下单|结算|提交订单|确认下单|去支付|支付).*");
    private static final Pattern RECOMMENDATION_INTENT = Pattern.compile(".*(推荐|性价比|值得买|买什么|怎么选|选购|适合通勤|降噪).*");
    private static final Pattern BUDGET_RANGE_PATTERN = Pattern.compile("([0-9]{2,6})\\s*(?:元|块|rmb)?\\s*(?:-|到|~|～|—|至)\\s*([0-9]{2,6})\\s*(?:元|块|rmb)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_MAX_PATTERN = Pattern.compile("([0-9]{2,6})\\s*(?:元|块|rmb)?\\s*(?:以内|以下|不超过|最多|上限)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_PREFIX_PATTERN = Pattern.compile("(?:预算|价位|价格)\\s*[:：]?\\s*([0-9]{2,6})\\s*(?:元|块|rmb)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_WAN_MAX_PATTERN = Pattern.compile("([0-9]{1,3})\\s*万\\s*(?:以内|以下|不超过|最多|上限|左右)?");

    private final Map<String, float[]> embeddingCache = new ConcurrentHashMap<>();
    private volatile Map<RouteType, float[]> routeCentroids;
    private volatile Map<ConversationWorkflowType, float[]> workflowCentroids;

    /**
     * 新建会话
     *
     * @return 新建的会话
     */
    public ChatSession createSession() {
        return chatSessionService.createSession();
    }

    /**
     * 处理用户聊天请求
     * 包括会话校验、限流、购物车意图识别与处理、智能回答与推荐结果整合
     *
     * <p>整体执行顺序（从强到弱）：
     * <ol>
     *   <li>会话与限流校验；</li>
     *   <li>若存在 ACTIVE 工作流：优先续跑（保证流程可控与连续性）；</li>
     *   <li>规则强覆盖：购物车/订单等工具链路、明确的流程 hint、明显的推荐意图；</li>
     *   <li>第一层轻量语义路由：在“流程/工具/推荐/闲聊”之间做粗分；</li>
     *   <li>若命中 WORKFLOW：第二层决定流程类型，并交给工作流 Graph 执行；</li>
     *   <li>若命中 TOOL/RECOMMENDATION：走对应业务服务；</li>
     *   <li>否则进入 CHAT：走大模型闲聊（并在必要时尝试规则兜底启动流程）。</li>
     * </ol>
     *
     * @param sessionId 会话ID
     * @param userId    用户ID（可为空；为空时使用演示用户）
     * @param message   用户消息
     * @return 带有回答、推荐与购物车信息的响应
     */
    public SendMessageResponse chat(String sessionId, String userId, String message) {
        // 0) 会话校验：会话不存在时，允许用历史记录自愈；否则直接失败
        var sessionOpt = chatSessionService.findSession(sessionId);
        if (sessionOpt.isEmpty()) {
            if (memoryService != null && memoryService.hasHistory(sessionId)) {
                chatSessionService.createSessionWithId(sessionId);
                sessionOpt = chatSessionService.findSession(sessionId);
            } else {
                log.warn("assistant.chat session_not_found, sessionId={}", sessionId);
                AssertUtil.fail(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "会话不存在或已过期");
            }
        }
        // 1) 限流：统一在断言点抛出业务异常，由全局异常处理器统一包装返回
        boolean allowed = rateLimiterService.allow("session:" + sessionId);
        AssertUtil.isTrue(allowed, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "请求过于频繁，请稍后再试");

        chatSessionService.increaseCount(sessionId);
        var session = sessionOpt.get();
        var resp = new SendMessageResponse(null, DEFAULT_SUGGESTIONS);
        Long effectiveUserId = resolveUserId(userId).orElse(DEMO_USER_ID);

        // 2) 轻量用户偏好抽取：当前仅解析预算区间，写入会话偏好，用于后续推荐/流程提示
        BudgetRange budget = parseBudgetPreference(message);
        if (budget != null) {
            chatSessionService.updateBudgetPreference(sessionId, budget.minYuan(), budget.maxYuan());
        }

        // 3) 若存在 ACTIVE 工作流：优先续跑，避免用户一句话把流程“打断并跳走”
        Optional<WorkflowChatResult> activeWorkflowResp = conversationWorkflowService != null
                ? conversationWorkflowService.tryHandleActive(sessionId, effectiveUserId, message)
                : Optional.empty();
        if (activeWorkflowResp.isPresent()) {
            WorkflowChatResult r = activeWorkflowResp.get();
            resp.setAnswer(r.getAnswer());
            if (r.isIncludeCart()) {
                resp.setCart(cartService.queryCart(effectiveUserId));
            }
            if (memoryService != null) {
                memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
            }
            log.info("assistant.route active_workflow_handled, sessionId={}, userId={}", sessionId, effectiveUserId);
            return resp;
        }

        // 4) 路由强覆盖（规则优先级 > 语义路由）：
        // - 工具链路：购物车/订单（排除售后，因为售后走流程更可控）
        // - 流程 hint：明显的“下单/售后/评价/改地址”等
        // - 推荐意图：明显的“推荐/怎么选/性价比”等
        boolean toolIntentOverride = isCartIntent(message)
                || (isOrderIntent(message) && !ORDER_AFTER_SALE_INTENT.matcher(message).matches());
        ConversationWorkflowType workflowTypeHint = detectWorkflowTypeHint(message);
        boolean recommendationOverride = isRecommendationIntent(message);
        String normalized = normalizeForRouter(message);
        RouteDecision routeDecision;
        if (toolIntentOverride) {
            routeDecision = new RouteDecision(RouteType.TOOL, 1.0, 0.0, false);
        } else if (workflowTypeHint != null) {
            routeDecision = new RouteDecision(RouteType.WORKFLOW, 1.0, 0.0, false);
        } else if (recommendationOverride) {
            routeDecision = new RouteDecision(RouteType.RECOMMENDATION, 1.0, 0.0, false);
        } else {
            // 5) 第一层轻量语义路由：embedding + 原型 centroid（避免引入大模型分类成本）
            routeDecision = decideRoute(normalized);
        }
        log.info(
                "assistant.route decided, sessionId={}, userId={}, route={}, score={}, secondScore={}, ambiguous={}, messageLen={}, preview={}",
                sessionId,
                effectiveUserId,
                routeDecision.routeType().name(),
                formatScore(routeDecision.topScore()),
                formatScore(routeDecision.secondScore()),
                routeDecision.ambiguous(),
                normalized.length(),
                preview(message)
        );

        if (routeDecision.routeType() == RouteType.CHAT && conversationWorkflowService != null) {
            // 6) CHAT 分支的规则兜底：如果消息实际上能触发流程，则尝试启动流程
            Optional<WorkflowChatResult> workflowResp = conversationWorkflowService.tryStart(sessionId, effectiveUserId, message, null);
            if (workflowResp.isPresent()) {
                WorkflowChatResult r = workflowResp.get();
                resp.setAnswer(r.getAnswer());
                if (r.isIncludeCart()) {
                    resp.setCart(cartService.queryCart(effectiveUserId));
                }
                if (memoryService != null) {
                    memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
                }
                log.info("assistant.route workflow_started_by_rules, sessionId={}, userId={}", sessionId, effectiveUserId);
                return resp;
            }
        }

        if (routeDecision.routeType() == RouteType.WORKFLOW && conversationWorkflowService != null) {
            // 7) 第二层：流程类细分（决定具体工作流类型），并交给工作流 Graph 执行
            WorkflowDecision workflowDecision = workflowTypeHint != null
                    ? new WorkflowDecision(workflowTypeHint, 1.0, 0.0, false)
                    : decideWorkflowType(normalized);
            log.info(
                    "assistant.route workflow_decided, sessionId={}, userId={}, workflowType={}, score={}, secondScore={}, ambiguous={}",
                    sessionId,
                    effectiveUserId,
                    workflowDecision.type() != null ? workflowDecision.type().name() : null,
                    formatScore(workflowDecision.topScore()),
                    formatScore(workflowDecision.secondScore()),
                    workflowDecision.ambiguous()
            );
            Optional<WorkflowChatResult> workflowResp = conversationWorkflowService.tryStart(
                    sessionId,
                    effectiveUserId,
                    message,
                    workflowDecision.type()
            );
            if (workflowResp.isPresent()) {
                WorkflowChatResult r = workflowResp.get();
                resp.setAnswer(r.getAnswer());
                if (r.isIncludeCart()) {
                    resp.setCart(cartService.queryCart(effectiveUserId));
                }
                if (memoryService != null) {
                    memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
                }
                log.info("assistant.route workflow_started, sessionId={}, userId={}, workflowType={}",
                        sessionId, effectiveUserId, workflowDecision.type() != null ? workflowDecision.type().name() : null);
                return resp;
            }
        }

        if (routeDecision.routeType() == RouteType.TOOL) {
            // 8) 工具链路：对购物车/订单进行确定性处理（非工作流/不走 Graph）
            if (isOrderIntent(message)) {
                String answer = shoppingAssistantService.handleOrderAction(effectiveUserId, message);
                resp.setAnswer(answer);
                resp.setCart(cartService.queryCart(effectiveUserId));
                if (memoryService != null) {
                    memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
                }
                log.info("assistant.route tool_order done, sessionId={}, userId={}", sessionId, effectiveUserId);
                return resp;
            }
            if (isCartIntent(message)) {
                String answer = shoppingAssistantService.handleCartAction(
                        effectiveUserId,
                        message,
                        session.getLastRecommendedProducts()
                );
                resp.setAnswer(answer);
                resp.setCart(cartService.queryCart(effectiveUserId));
                if (memoryService != null) {
                    memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
                }
                log.info("assistant.route tool_cart done, sessionId={}, userId={}", sessionId, effectiveUserId);
                return resp;
            }
        }

        if (routeDecision.routeType() == RouteType.RECOMMENDATION) {
            // 9) 推荐链路：结构化推荐 + 可读输出，并记录本次推荐快照用于“第一个商品”等指代解析
            RecommendationRequest recReq = new RecommendationRequest();
            recReq.setScene("ROUTE_RECO");
            recReq.setQuery(message);
            RecommendationResponse recResp = recommendationService.recommend(recReq);
            if (recResp != null && recResp.getItems() != null && !recResp.getItems().isEmpty()) {
                resp.setProducts(recResp.getItems());
                resp.setAnswer(buildChatAnswerFromProducts(recResp.getItems()));
                chatSessionService.updateLastRecommendedProducts(sessionId, recResp.getItems().stream()
                        .map(item -> {
                            ChatRecommendedProduct p = new ChatRecommendedProduct();
                            p.setProductId(item.getProductId());
                            p.setTitle(item.getTitle());
                            return p;
                        })
                        .collect(Collectors.toList()));
                log.info("assistant.route reco done, sessionId={}, userId={}, items={}",
                        sessionId, effectiveUserId, recResp.getItems().size());
            } else {
                resp.setAnswer("我还没找到适合你的推荐条件。\n你可以补充：预算、使用场景、偏好品牌/尺寸等，我再为你推荐。");
                log.info("assistant.route reco empty, sessionId={}, userId={}", sessionId, effectiveUserId);
            }
            if (memoryService != null) {
                memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
            }
            return resp;
        }

        // 10) 闲聊链路：走大模型对话（可结合记忆/上下文，由 shoppingAssistantService 负责）
        ChatRequest chatRequest = new ChatRequest();
        chatRequest.setMessage(message);
        chatRequest.setUserId(String.valueOf(effectiveUserId));
        chatRequest.setSessionId(sessionId);
        chatRequest.setScene("chat");
        String answer = shoppingAssistantService.chat(chatRequest);
        resp.setAnswer(answer);
        if (memoryService != null) {
            memoryService.recordChatTurn(sessionId, effectiveUserId, message, resp);
        }
        log.info("assistant.route chat done, sessionId={}, userId={}", sessionId, effectiveUserId);
        return resp;
    }

    /**
     * 第一层轻量语义路由：将输入粗分为流程/工具/推荐/闲聊。
     *
     * <p>实现策略：对每个路由类型维护一组“原型语句”，先对原型 embedding 求 centroid，运行时对输入 embedding，
     * 计算与各 centroid 的 cosine 相似度，取最高者作为候选。若低置信度或歧义（top 与 second 差值过小），回退到 CHAT。
     *
     * @param message 归一化后的消息（避免长文本与噪声影响）
     * @return 路由决策结果（含置信度与歧义标记）
     */
    private RouteDecision decideRoute(String message) {
        if (!isRouterEnabled() || embeddingModel == null) {
            return new RouteDecision(RouteType.CHAT, 0.0, 0.0, true);
        }
        ensureRouteCentroidsInitialized();
        float[] msgVec = embedText(message);
        if (msgVec == null) {
            return new RouteDecision(RouteType.CHAT, 0.0, 0.0, true);
        }
        double top = -1;
        double second = -1;
        RouteType best = RouteType.CHAT;
        for (Map.Entry<RouteType, float[]> entry : routeCentroids.entrySet()) {
            double s = cosine(msgVec, entry.getValue());
            if (s > top) {
                second = top;
                top = s;
                best = entry.getKey();
            } else if (s > second) {
                second = s;
            }
        }
        boolean ambiguous = top < lowConfidenceThreshold() || (top - second) < ambiguousMargin();
        RouteType decided = ambiguous ? RouteType.CHAT : best;
        return new RouteDecision(decided, top, second, ambiguous);
    }

    /**
     * 第二层（流程类内部）分类：当第一层命中 WORKFLOW 时，判定具体工作流类型（下单/售后/评价/改地址）。
     *
     * <p>注意：最终是否进入工作流由 ConversationWorkflowService.tryStart 决定；当该层判定歧义时返回 null，
     * 会交由 tryStart 再做规则触发（或上层继续走 CHAT 兜底）。
     *
     * @param message 归一化后的消息
     * @return 工作流类型决策（可能为 null，表示歧义/不确定）
     */
    private WorkflowDecision decideWorkflowType(String message) {
        if (!isRouterEnabled() || embeddingModel == null) {
            return new WorkflowDecision(null, 0.0, 0.0, true);
        }
        ensureWorkflowCentroidsInitialized();
        float[] msgVec = embedText(message);
        if (msgVec == null) {
            return new WorkflowDecision(null, 0.0, 0.0, true);
        }
        double top = -1;
        double second = -1;
        ConversationWorkflowType best = null;
        for (Map.Entry<ConversationWorkflowType, float[]> entry : workflowCentroids.entrySet()) {
            double s = cosine(msgVec, entry.getValue());
            if (s > top) {
                second = top;
                top = s;
                best = entry.getKey();
            } else if (s > second) {
                second = s;
            }
        }
        boolean ambiguous = best == null || top < lowConfidenceThreshold() || (top - second) < ambiguousMargin();
        return new WorkflowDecision(ambiguous ? null : best, top, second, ambiguous);
    }

    private void ensureRouteCentroidsInitialized() {
        if (routeCentroids != null) {
            return;
        }
        synchronized (this) {
            if (routeCentroids != null) {
                return;
            }
            Map<RouteType, float[]> centroids = new java.util.EnumMap<>(RouteType.class);
            IntentRouterProperties.RoutePrototypes protos = intentRouterProperties != null
                    ? intentRouterProperties.getRoutePrototypes()
                    : null;
            if (protos == null) {
                protos = new IntentRouterProperties.RoutePrototypes();
            }
            centroids.put(RouteType.WORKFLOW, centroid(safeList(protos != null ? protos.getWorkflow() : null)));
            centroids.put(RouteType.TOOL, centroid(safeList(protos != null ? protos.getTool() : null)));
            centroids.put(RouteType.RECOMMENDATION, centroid(safeList(protos != null ? protos.getRecommendation() : null)));
            centroids.put(RouteType.CHAT, centroid(safeList(protos != null ? protos.getChat() : null)));
            routeCentroids = centroids;
        }
    }

    private void ensureWorkflowCentroidsInitialized() {
        if (workflowCentroids != null) {
            return;
        }
        synchronized (this) {
            if (workflowCentroids != null) {
                return;
            }
            Map<ConversationWorkflowType, float[]> centroids = new java.util.EnumMap<>(ConversationWorkflowType.class);
            IntentRouterProperties.WorkflowPrototypes protos = intentRouterProperties != null
                    ? intentRouterProperties.getWorkflowPrototypes()
                    : null;
            if (protos == null) {
                protos = new IntentRouterProperties.WorkflowPrototypes();
            }
            centroids.put(ConversationWorkflowType.ORDER_CHECKOUT, centroid(safeList(protos != null ? protos.getOrderCheckout() : null)));
            centroids.put(ConversationWorkflowType.AFTER_SALE, centroid(safeList(protos != null ? protos.getAfterSale() : null)));
            centroids.put(ConversationWorkflowType.REVIEW, centroid(safeList(protos != null ? protos.getReview() : null)));
            centroids.put(ConversationWorkflowType.ADDRESS_CHANGE, centroid(safeList(protos != null ? protos.getAddressChange() : null)));
            workflowCentroids = centroids;
        }
    }

    private float[] centroid(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return null;
        }
        float[] sum = null;
        int count = 0;
        for (String t : texts) {
            float[] v = embedText(normalizeForRouter(t));
            if (v == null) {
                continue;
            }
            if (sum == null) {
                sum = new float[v.length];
            }
            if (sum.length != v.length) {
                continue;
            }
            for (int i = 0; i < v.length; i++) {
                sum[i] += v[i];
            }
            count++;
        }
        if (sum == null || count == 0) {
            return null;
        }
        for (int i = 0; i < sum.length; i++) {
            sum[i] = sum[i] / count;
        }
        return sum;
    }

    private float[] embedText(String message) {
        String key = message == null ? "" : message;
        float[] cached = embeddingCache.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            float[] v = embeddingModel.embed(key);
            if (v == null) {
                return null;
            }
            embeddingCache.put(key, v);
            return v;
        } catch (Exception e) {
            log.warn("assistant.route embedding_failed, messageLen={}, preview={}", key.length(), preview(key), e);
            return null;
        }
    }

    private double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length == 0 || b.length == 0 || a.length != b.length) {
            return -1;
        }
        double dot = 0;
        double na = 0;
        double nb = 0;
        for (int i = 0; i < a.length; i++) {
            double da = a[i];
            double db = b[i];
            dot += da * db;
            na += da * da;
            nb += db * db;
        }
        if (na <= 0 || nb <= 0) {
            return -1;
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    private String normalizeForRouter(String message) {
        if (message == null) {
            return "";
        }
        String s = message.replaceAll("\\s+", " ").trim();
        int maxChars = maxMessageChars();
        if (s.length() > maxChars) {
            s = s.substring(0, maxChars);
        }
        return s.toLowerCase(Locale.ROOT);
    }

    private boolean isRouterEnabled() {
        return intentRouterProperties == null || intentRouterProperties.isEnabled();
    }

    private ConversationWorkflowType detectWorkflowTypeHint(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String s = message.trim();
        if (ORDER_AFTER_SALE_INTENT.matcher(s).matches()) {
            return ConversationWorkflowType.AFTER_SALE;
        }
        if (WORKFLOW_REVIEW_INTENT.matcher(s).matches()) {
            return ConversationWorkflowType.REVIEW;
        }
        if (WORKFLOW_ADDRESS_INTENT.matcher(s).matches()) {
            return ConversationWorkflowType.ADDRESS_CHANGE;
        }
        if (WORKFLOW_ORDER_CHECKOUT_INTENT.matcher(s).matches()) {
            return ConversationWorkflowType.ORDER_CHECKOUT;
        }
        return null;
    }

    private boolean isRecommendationIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        return RECOMMENDATION_INTENT.matcher(message.trim()).matches();
    }

    private int maxMessageChars() {
        if (intentRouterProperties == null) {
            return 500;
        }
        return Math.max(1, intentRouterProperties.getMaxMessageChars());
    }

    private double lowConfidenceThreshold() {
        if (intentRouterProperties == null) {
            return 0.33;
        }
        return intentRouterProperties.getLowConfidenceThreshold();
    }

    private double ambiguousMargin() {
        if (intentRouterProperties == null) {
            return 0.05;
        }
        return intentRouterProperties.getAmbiguousMargin();
    }

    private List<String> safeList(List<String> input) {
        if (input == null) {
            return List.of();
        }
        return input;
    }

    private String formatScore(double v) {
        if (v < 0) {
            return "-1";
        }
        return String.format(Locale.ROOT, "%.4f", v);
    }

    private String preview(String message) {
        if (message == null) {
            return "";
        }
        String s = message.replaceAll("\\s+", " ").trim();
        if (s.length() <= 80) {
            return s;
        }
        return s.substring(0, 80) + "...";
    }

    private boolean isCartIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.trim();
        return CART_QUERY_INTENT.matcher(s).matches()
                || CART_ADD_INTENT.matcher(s).matches()
                || CART_UPDATE_INTENT.matcher(s).matches()
                || CART_DELETE_INTENT.matcher(s).matches();
    }

    private boolean isOrderIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.trim();
        return ORDER_QUERY_INTENT.matcher(s).matches()
                || ORDER_SUBMIT_INTENT.matcher(s).matches()
                || ORDER_CANCEL_INTENT.matcher(s).matches()
                || ORDER_RECEIVE_INTENT.matcher(s).matches()
                || ORDER_AFTER_SALE_INTENT.matcher(s).matches();
    }

    private boolean isOrderConfirmIntent(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        if (!s.contains("确认") && !s.contains("确定") && !s.contains("是的") && !s.equalsIgnoreCase("ok")) {
            return false;
        }
        return s.contains("下单") || s.contains("订单") || s.contains("结算");
    }

    private java.util.Optional<Long> resolveUserId(String rawUserId) {
        if (rawUserId == null || rawUserId.isBlank()) {
            return java.util.Optional.empty();
        }
        String s = rawUserId.trim();
        if (!s.matches("\\d+")) {
            return java.util.Optional.empty();
        }
        try {
            long v = Long.parseLong(s);
            return v > 0 ? java.util.Optional.of(v) : java.util.Optional.empty();
        } catch (NumberFormatException e) {
            return java.util.Optional.empty();
        }
    }

    /**
     * 根据结构化推荐生成面向用户的可读答案
     *
     * @param items 推荐项
     * @return 展示文案
     */
    private String buildChatAnswerFromProducts(List<ProductRecommendationItem> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("我为你推荐以下几款：\n");
        final String INDENT = "\u00A0\u00A0\u00A0";
        for (int i = 0; i < items.size(); i++) {
            ProductRecommendationItem item = items.get(i);
            String title = item != null && item.getTitle() != null ? item.getTitle().trim() : "";
            if (title.isEmpty()) {
                title = "推荐商品";
            }
            String brand = item != null && item.getBrand() != null ? item.getBrand().trim() : "";
            String spec = item != null && item.getSpec() != null ? item.getSpec().trim() : "";
            String reason = item != null && item.getReason() != null ? item.getReason().trim() : "";
            sb.append(INDENT).append(" **").append(title).append("**");
            if (!brand.isEmpty()) {
                sb.append(INDENT).append("品牌：").append(brand);
            }
            sb.append(INDENT).append("规格：").append(spec.isEmpty() ? "未提供具体配置" : spec);
            if (!reason.isEmpty()) {
                sb.append(INDENT).append("推荐理由：").append(reason);
            }
            if (i < items.size() - 1) {
                sb.append("\n");
            }
        }
        sb.append("\n\n如果你告诉我你的预算上限、常用场景（办公/编程/游戏）和偏好（轻薄/续航/屏幕），我可以再精确筛选。");
        return sb.toString();
    }

    private BudgetRange parseBudgetPreference(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String s = message.replaceAll("\\s+", "");
        java.util.regex.Matcher range = BUDGET_RANGE_PATTERN.matcher(s);
        if (range.find()) {
            Integer a = parsePositiveInt(range.group(1));
            Integer b = parsePositiveInt(range.group(2));
            if (a == null && b == null) {
                return null;
            }
            if (a != null && b != null) {
                return a <= b ? new BudgetRange(a, b) : new BudgetRange(b, a);
            }
            return new BudgetRange(a, b);
        }
        java.util.regex.Matcher max = BUDGET_MAX_PATTERN.matcher(s);
        if (max.find()) {
            Integer v = parsePositiveInt(max.group(1));
            return v != null ? new BudgetRange(null, v) : null;
        }
        java.util.regex.Matcher prefix = BUDGET_PREFIX_PATTERN.matcher(s);
        if (prefix.find()) {
            Integer v = parsePositiveInt(prefix.group(1));
            return v != null ? new BudgetRange(null, v) : null;
        }
        java.util.regex.Matcher wan = BUDGET_WAN_MAX_PATTERN.matcher(s);
        if (wan.find()) {
            Integer v = parsePositiveInt(wan.group(1));
            if (v == null) {
                return null;
            }
            return new BudgetRange(null, v * 10000);
        }
        return null;
    }

    private Integer parsePositiveInt(String s) {
        if (s == null) {
            return null;
        }
        String v = s.trim();
        if (!v.matches("\\d+")) {
            return null;
        }
        try {
            int n = Integer.parseInt(v);
            return n > 0 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
