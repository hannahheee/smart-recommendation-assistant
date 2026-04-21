package cn.net.susan.sra.workflow;

import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.service.CartSelectionService;
import cn.net.susan.sra.service.CartService;
import cn.net.susan.sra.service.OrderService;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncEdgeAction;
import com.alibaba.cloud.ai.graph.action.AsyncNodeAction;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 对话工作流服务（业务流程级编排）。
 *
 * <p>目标：将“聊天式指令”升级为“可控流程”，为关键电商链路提供状态机能力：
 * 下单、售后、评价、改地址。每个流程由一组节点组成，节点执行具备：
 * 1) 状态持久化（Mongo），支持断点续聊；
 * 2) 校验与提示（缺参会引导补齐）；
 * 3) 重试（有限次数）；
 * 4) 回滚/取消（例如下单后可取消订单，改地址可撤销工单）。
 *
 * <p>该服务只处理流程型意图；未命中工作流时返回空，由上层继续走原有聊天/推荐/工具调用链路。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ConversationWorkflowService {

    private static final Pattern ORDER_TRIGGER = Pattern.compile(".*(下单|结算|提交订单|确认订单|去支付|支付).*");
    private static final Pattern AFTER_SALE_TRIGGER = Pattern.compile(".*(退货|退款|售后|申请售后|申请退货|申请退款).*");
    private static final Pattern REVIEW_TRIGGER = Pattern.compile(".*(评价|评论|晒单|打分|评分).*");
    private static final Pattern ADDRESS_TRIGGER = Pattern.compile(".*(改地址|修改地址|更换地址|收货地址|改收货地址).*");
    private static final Pattern CANCEL_FLOW_TRIGGER = Pattern.compile(".*(取消流程|退出流程|不办了|算了|停止|结束流程).*");

    private static final Pattern ORDER_CODE_PATTERN = Pattern.compile("(?:订单号|orderNo|orderCode|tradeCode|sn|code)\\s*[:=：]?\\s*([A-Za-z0-9_-]{6,})", Pattern.CASE_INSENSITIVE);
    private static final Pattern CART_ITEM_ID_PATTERN = Pattern.compile("(?:条目ID|cartItemId)\\s*[:=：]?\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCORE_PATTERN = Pattern.compile("(?:评分|打分|分数|score)\\s*[:=：]?\\s*([1-5])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PURE_SCORE_PATTERN = Pattern.compile("^\\s*([1-5])\\s*$");
    private static final Pattern ANONYMOUS_PATTERN = Pattern.compile(".*(匿名|不匿名|实名).*");
    private static final Pattern ONLY_REFUND_PATTERN = Pattern.compile(".*(仅退款|只退款|退款不退货|不用退货).*");
    private static final Pattern QUALITY_PATTERN = Pattern.compile(".*(质量|坏了|故障|开不了机|不能用|破损|瑕疵|缺陷).*");
    private static final Pattern ORDINAL_PATTERN = Pattern.compile("第\\s*([0-9]+|一|二|三|四|五|六|七|八|九|十)\\s*个?");
    private static final Pattern RETRY_PATTERN = Pattern.compile(".*(重试|再试一次|retry).*", Pattern.CASE_INSENSITIVE);

    private static final String NODE_ORDER_COLLECT_ITEMS = "ORDER_COLLECT_ITEMS";
    private static final String NODE_ORDER_VALIDATE = "ORDER_VALIDATE";
    private static final String NODE_ORDER_SUBMIT = "ORDER_SUBMIT";
    private static final String NODE_ORDER_PAY_GUIDE = "ORDER_PAY_GUIDE";

    private static final String NODE_AFTER_SALE_COLLECT = "AFTER_SALE_COLLECT";
    private static final String NODE_AFTER_SALE_RULE = "AFTER_SALE_RULE_CHECK";
    private static final String NODE_AFTER_SALE_SUBMIT = "AFTER_SALE_SUBMIT";

    private static final String NODE_REVIEW_COLLECT = "REVIEW_COLLECT";
    private static final String NODE_REVIEW_SUBMIT = "REVIEW_SUBMIT";

    private static final String NODE_ADDRESS_COLLECT = "ADDRESS_COLLECT";
    private static final String NODE_ADDRESS_SUBMIT = "ADDRESS_SUBMIT";
    private static final String NODE_DISPATCH = "WORKFLOW_DISPATCH";
    private static final String NODE_UNSUPPORTED = "WORKFLOW_UNSUPPORTED";

    private static final String STATE_INSTANCE_ID = "instanceId";
    private static final String STATE_INSTANCE = "instance";
    private static final String STATE_MESSAGE = "message";
    private static final String STATE_DISPATCH_TARGET = "dispatchTarget";
    private static final String STATE_WORKFLOW_RESULT = "workflowResult";

    private static final String CTX_CART_ITEM_IDS = "cartItemIds";
    private static final String CTX_ORDER_NO = "orderNo";
    private static final String CTX_ORDER_CODE = "orderCode";
    private static final String CTX_AFTER_SALE_TYPE = "afterSaleType";
    private static final String CTX_AFTER_SALE_REASON = "afterSaleReason";
    private static final String CTX_REVIEW_SCORE = "reviewScore";
    private static final String CTX_REVIEW_CONTENT = "reviewContent";
    private static final String CTX_REVIEW_ANONYMOUS = "reviewAnonymous";
    private static final String CTX_ADDRESS_TEXT = "addressText";
    private static final String CTX_TICKET_ID = "ticketId";

    private static final int MAX_RETRY = 2;
    private static final int MAX_EVENTS = 60;

    private final ConversationWorkflowRepository conversationWorkflowRepository;
    private final WorkOrderRepository workOrderRepository;
    private final CartService cartService;
    private final CartSelectionService cartSelectionService;
    private final OrderService orderService;
    private CompiledGraph compiledWorkflowGraph;

    @PostConstruct
    public void initWorkflowGraph() {
        this.compiledWorkflowGraph = buildWorkflowGraph();
    }

    private CompiledGraph buildWorkflowGraph() {
        try {
            StateGraph graph = new StateGraph()
                    .addNode(NODE_DISPATCH, AsyncNodeAction.node_async(this::dispatchNode))
                    .addNode(NODE_ORDER_COLLECT_ITEMS, AsyncNodeAction.node_async(this::runOrderCollectNode))
                    .addNode(NODE_ORDER_VALIDATE, AsyncNodeAction.node_async(this::runOrderValidateNode))
                    .addNode(NODE_ORDER_SUBMIT, AsyncNodeAction.node_async(this::runOrderSubmitNode))
                    .addNode(NODE_ORDER_PAY_GUIDE, AsyncNodeAction.node_async(this::runOrderPayGuideNode))
                    .addNode(NODE_AFTER_SALE_COLLECT, AsyncNodeAction.node_async(this::runAfterSaleCollectNode))
                    .addNode(NODE_AFTER_SALE_RULE, AsyncNodeAction.node_async(this::runAfterSaleRuleNode))
                    .addNode(NODE_AFTER_SALE_SUBMIT, AsyncNodeAction.node_async(this::runAfterSaleSubmitNode))
                    .addNode(NODE_REVIEW_COLLECT, AsyncNodeAction.node_async(this::runReviewCollectNode))
                    .addNode(NODE_REVIEW_SUBMIT, AsyncNodeAction.node_async(this::runReviewSubmitNode))
                    .addNode(NODE_ADDRESS_COLLECT, AsyncNodeAction.node_async(this::runAddressCollectNode))
                    .addNode(NODE_ADDRESS_SUBMIT, AsyncNodeAction.node_async(this::runAddressSubmitNode))
                    .addNode(NODE_UNSUPPORTED, AsyncNodeAction.node_async(this::runUnsupportedNode))
                    .addEdge(StateGraph.START, NODE_DISPATCH)
                    .addConditionalEdges(NODE_DISPATCH, AsyncEdgeAction.edge_async(this::routeFromDispatcher), Map.ofEntries(
                            Map.entry(NODE_ORDER_COLLECT_ITEMS, NODE_ORDER_COLLECT_ITEMS),
                            Map.entry(NODE_ORDER_VALIDATE, NODE_ORDER_VALIDATE),
                            Map.entry(NODE_ORDER_SUBMIT, NODE_ORDER_SUBMIT),
                            Map.entry(NODE_ORDER_PAY_GUIDE, NODE_ORDER_PAY_GUIDE),
                            Map.entry(NODE_AFTER_SALE_COLLECT, NODE_AFTER_SALE_COLLECT),
                            Map.entry(NODE_AFTER_SALE_RULE, NODE_AFTER_SALE_RULE),
                            Map.entry(NODE_AFTER_SALE_SUBMIT, NODE_AFTER_SALE_SUBMIT),
                            Map.entry(NODE_REVIEW_COLLECT, NODE_REVIEW_COLLECT),
                            Map.entry(NODE_REVIEW_SUBMIT, NODE_REVIEW_SUBMIT),
                            Map.entry(NODE_ADDRESS_COLLECT, NODE_ADDRESS_COLLECT),
                            Map.entry(NODE_ADDRESS_SUBMIT, NODE_ADDRESS_SUBMIT),
                            Map.entry(NODE_UNSUPPORTED, NODE_UNSUPPORTED)
                    ));

            graph.addEdge(NODE_ORDER_COLLECT_ITEMS, StateGraph.END);
            graph.addEdge(NODE_ORDER_VALIDATE, StateGraph.END);
            graph.addEdge(NODE_ORDER_SUBMIT, StateGraph.END);
            graph.addEdge(NODE_ORDER_PAY_GUIDE, StateGraph.END);
            graph.addEdge(NODE_AFTER_SALE_COLLECT, StateGraph.END);
            graph.addEdge(NODE_AFTER_SALE_RULE, StateGraph.END);
            graph.addEdge(NODE_AFTER_SALE_SUBMIT, StateGraph.END);
            graph.addEdge(NODE_REVIEW_COLLECT, StateGraph.END);
            graph.addEdge(NODE_REVIEW_SUBMIT, StateGraph.END);
            graph.addEdge(NODE_ADDRESS_COLLECT, StateGraph.END);
            graph.addEdge(NODE_ADDRESS_SUBMIT, StateGraph.END);
            graph.addEdge(NODE_UNSUPPORTED, StateGraph.END);
            return graph.compile();
        } catch (GraphStateException e) {
            throw new IllegalStateException("Failed to initialize conversation workflow graph", e);
        }
    }

    /**
     * 尝试处理一条用户消息。
     *
     * <p>处理策略：
     * 1) 优先续跑当前会话的 ACTIVE 工作流（若存在）；
     * 2) 若不存在 ACTIVE 工作流，则根据消息触发词创建对应流程实例并进入首节点；
     * 3) 若消息不属于流程意图，则返回空（由上层继续走非工作流链路）。
     *
     * @param sessionId 会话 ID（用于定位工作流实例）
     * @param userId    用户 ID（用于隔离与审计）
     * @param message   用户消息
     * @return 若命中工作流则返回工作流回复；否则返回空
     */
    public Optional<WorkflowChatResult> tryHandle(String sessionId, Long userId, String message) {
        if (sessionId == null || sessionId.isBlank() || userId == null || userId <= 0) {
            return Optional.empty();
        }
        String msg = message == null ? "" : message.trim();
        if (msg.isEmpty()) {
            return Optional.empty();
        }

        Optional<ConversationWorkflowInstanceDocument> activeOpt = conversationWorkflowRepository
                .findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(sessionId, userId, ConversationWorkflowStatus.ACTIVE);

        if (activeOpt.isPresent()) {
            return Optional.of(handleActive(activeOpt.get(), msg));
        }

        ConversationWorkflowType type = detectStartType(msg);
        if (type == null) {
            return Optional.empty();
        }
        ConversationWorkflowInstanceDocument instance = createInstance(sessionId, userId, type);
        conversationWorkflowRepository.save(instance);
        return Optional.of(handleActive(instance, msg));
    }

    public Optional<WorkflowChatResult> tryHandleActive(String sessionId, Long userId, String message) {
        if (sessionId == null || sessionId.isBlank() || userId == null || userId <= 0) {
            return Optional.empty();
        }
        String msg = message == null ? "" : message.trim();
        if (msg.isEmpty()) {
            return Optional.empty();
        }
        Optional<ConversationWorkflowInstanceDocument> activeOpt = conversationWorkflowRepository
                .findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(sessionId, userId, ConversationWorkflowStatus.ACTIVE);
        return activeOpt.map(doc -> handleActive(doc, msg));
    }

    public Optional<WorkflowChatResult> tryStart(String sessionId, Long userId, String message, ConversationWorkflowType typeHint) {
        if (sessionId == null || sessionId.isBlank() || userId == null || userId <= 0) {
            return Optional.empty();
        }
        String msg = message == null ? "" : message.trim();
        if (msg.isEmpty()) {
            return Optional.empty();
        }
        Optional<ConversationWorkflowInstanceDocument> activeOpt = conversationWorkflowRepository
                .findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(sessionId, userId, ConversationWorkflowStatus.ACTIVE);
        if (activeOpt.isPresent()) {
            return Optional.of(handleActive(activeOpt.get(), msg));
        }
        ConversationWorkflowType type = typeHint != null ? typeHint : detectStartType(msg);
        if (type == null) {
            return Optional.empty();
        }
        ConversationWorkflowInstanceDocument instance = createInstance(sessionId, userId, type);
        conversationWorkflowRepository.save(instance);
        return Optional.of(handleActive(instance, msg));
    }

    private WorkflowChatResult handleActive(ConversationWorkflowInstanceDocument instance, String message) {
        if (CANCEL_FLOW_TRIGGER.matcher(message).matches()) {
            return cancelWorkflow(instance, message);
        }
        if (instance.getId() == null || instance.getId().isBlank()) {
            return handleByType(instance, message, false);
        }
        ensureGraphInitialized();
        Map<String, Object> input = new HashMap<>();
        input.put(STATE_INSTANCE_ID, instance.getId());
        input.put(STATE_INSTANCE, instance);
        input.put(STATE_MESSAGE, message);
        try {
            Optional<OverAllState> output = compiledWorkflowGraph.call(input);
            if (output.isEmpty()) {
                return completeWith(instance, "流程执行失败，已为你退出流程。", ConversationWorkflowStatus.FAILED, false);
            }
            syncInstanceFromState(instance, output.get());
            Object result = output.get().value(STATE_WORKFLOW_RESULT).orElse(null);
            if (result instanceof WorkflowChatResult chatResult) {
                return chatResult;
            }
            return handleByType(instance, message, false);
        } catch (Exception ex) {
            log.error("workflow.graph.call_failed, instanceId={}", instance.getId(), ex);
            return handleByType(instance, message, true);
        }
    }

    private WorkflowChatResult handleByType(ConversationWorkflowInstanceDocument instance, String message) {
        return handleByType(instance, message, false);
    }

    private WorkflowChatResult handleByType(ConversationWorkflowInstanceDocument instance, String message, boolean fastForward) {
        if (instance.getType() == ConversationWorkflowType.ORDER_CHECKOUT) {
            return handleOrderWorkflow(instance, message, fastForward);
        }
        if (instance.getType() == ConversationWorkflowType.AFTER_SALE) {
            return handleAfterSaleWorkflow(instance, message);
        }
        if (instance.getType() == ConversationWorkflowType.REVIEW) {
            return handleReviewWorkflow(instance, message);
        }
        if (instance.getType() == ConversationWorkflowType.ADDRESS_CHANGE) {
            return handleAddressWorkflow(instance, message);
        }
        return completeWith(instance, "当前流程类型不支持，已为你退出流程。", ConversationWorkflowStatus.CANCELED, false);
    }

    private void ensureGraphInitialized() {
        if (compiledWorkflowGraph == null) {
            compiledWorkflowGraph = buildWorkflowGraph();
        }
    }

    private void syncInstanceFromState(ConversationWorkflowInstanceDocument target, OverAllState state) {
        if (target == null || state == null) {
            return;
        }
        Optional<ConversationWorkflowInstanceDocument> opt = state.value(STATE_INSTANCE, ConversationWorkflowInstanceDocument.class);
        if (opt.isEmpty()) {
            return;
        }
        ConversationWorkflowInstanceDocument from = opt.get();
        if (from == null || from == target) {
            return;
        }
        target.setType(from.getType());
        target.setStatus(from.getStatus());
        target.setCurrentNode(from.getCurrentNode());
        target.setRetryCount(from.getRetryCount());
        target.setUpdatedAt(from.getUpdatedAt());
        target.setContext(from.getContext());
        target.setEvents(from.getEvents());
    }

    private ConversationWorkflowType detectStartType(String message) {
        if (AFTER_SALE_TRIGGER.matcher(message).matches()) {
            return ConversationWorkflowType.AFTER_SALE;
        }
        if (REVIEW_TRIGGER.matcher(message).matches()) {
            return ConversationWorkflowType.REVIEW;
        }
        if (ADDRESS_TRIGGER.matcher(message).matches()) {
            return ConversationWorkflowType.ADDRESS_CHANGE;
        }
        if (ORDER_TRIGGER.matcher(message).matches()) {
            return ConversationWorkflowType.ORDER_CHECKOUT;
        }
        return null;
    }

    private ConversationWorkflowInstanceDocument createInstance(String sessionId, Long userId, ConversationWorkflowType type) {
        ConversationWorkflowInstanceDocument doc = new ConversationWorkflowInstanceDocument();
        doc.setSessionId(sessionId);
        doc.setUserId(userId);
        doc.setType(type);
        doc.setStatus(ConversationWorkflowStatus.ACTIVE);
        doc.setContext(new HashMap<>());
        doc.setEvents(new ArrayList<>());
        doc.setRetryCount(0);
        doc.setCreatedAt(Instant.now());
        doc.setUpdatedAt(Instant.now());
        doc.setCurrentNode(initialNode(type));
        recordEvent(doc, "START", "enter", "type=" + type);
        return doc;
    }

    private String initialNode(ConversationWorkflowType type) {
        return switch (type) {
            case ORDER_CHECKOUT -> NODE_ORDER_COLLECT_ITEMS;
            case AFTER_SALE -> NODE_AFTER_SALE_COLLECT;
            case REVIEW -> NODE_REVIEW_COLLECT;
            case ADDRESS_CHANGE -> NODE_ADDRESS_COLLECT;
        };
    }

    private Map<String, Object> dispatchNode(OverAllState state) {
        ConversationWorkflowInstanceDocument instance = loadInstanceFromState(state);
        if (instance == null || instance.getStatus() != ConversationWorkflowStatus.ACTIVE) {
            return Map.of(STATE_DISPATCH_TARGET, NODE_UNSUPPORTED);
        }
        String message = state.value(STATE_MESSAGE, String.class).orElse("");
        String target = decideDispatchTarget(instance, message);
        return Map.of(STATE_DISPATCH_TARGET, target);
    }

    private String routeFromDispatcher(OverAllState state) {
        return state.value(STATE_DISPATCH_TARGET, String.class).orElse(NODE_UNSUPPORTED);
    }

    private Map<String, Object> runOrderCollectNode(OverAllState state) {
        return executeNode(state, this::orderCollectItems);
    }

    private Map<String, Object> runOrderValidateNode(OverAllState state) {
        return executeNode(state, this::orderValidate);
    }

    private Map<String, Object> runOrderSubmitNode(OverAllState state) {
        return executeNode(state, this::orderSubmit);
    }

    private Map<String, Object> runOrderPayGuideNode(OverAllState state) {
        return executeNode(state, this::orderPayGuide);
    }

    private Map<String, Object> runAfterSaleCollectNode(OverAllState state) {
        return executeNode(state, this::afterSaleCollect);
    }

    private Map<String, Object> runAfterSaleRuleNode(OverAllState state) {
        return executeNode(state, this::afterSaleRuleCheck);
    }

    private Map<String, Object> runAfterSaleSubmitNode(OverAllState state) {
        return executeNode(state, this::afterSaleSubmit);
    }

    private Map<String, Object> runReviewCollectNode(OverAllState state) {
        return executeNode(state, this::reviewCollect);
    }

    private Map<String, Object> runReviewSubmitNode(OverAllState state) {
        return executeNode(state, this::reviewSubmit);
    }

    private Map<String, Object> runAddressCollectNode(OverAllState state) {
        return executeNode(state, this::addressCollect);
    }

    private Map<String, Object> runAddressSubmitNode(OverAllState state) {
        return executeNode(state, this::addressSubmit);
    }

    private Map<String, Object> runUnsupportedNode(OverAllState state) {
        ConversationWorkflowInstanceDocument instance = loadInstanceFromState(state);
        if (instance == null) {
            return Map.of(STATE_WORKFLOW_RESULT, new WorkflowChatResult("流程上下文丢失，请重新发起。", false));
        }
        WorkflowChatResult result = completeWith(instance, "当前流程节点不支持，已为你退出流程。", ConversationWorkflowStatus.CANCELED, false);
        return Map.of(STATE_WORKFLOW_RESULT, result);
    }

    private Map<String, Object> executeNode(OverAllState state, WorkflowNodeExecutor executor) {
        ConversationWorkflowInstanceDocument instance = loadInstanceFromState(state);
        String message = state.value(STATE_MESSAGE, String.class).orElse("");
        if (instance == null) {
            return Map.of(STATE_WORKFLOW_RESULT, new WorkflowChatResult("流程上下文丢失，请重新发起。", false));
        }
        WorkflowChatResult result = executor.execute(instance, message);
        return Map.of(STATE_WORKFLOW_RESULT, result);
    }

    private ConversationWorkflowInstanceDocument loadInstanceFromState(OverAllState state) {
        Optional<ConversationWorkflowInstanceDocument> fromState = state.value(STATE_INSTANCE, ConversationWorkflowInstanceDocument.class);
        if (fromState.isPresent()) {
            return fromState.get();
        }
        String instanceId = state.value(STATE_INSTANCE_ID, String.class).orElse(null);
        if (instanceId == null || instanceId.isBlank()) {
            return null;
        }
        return conversationWorkflowRepository.findById(instanceId).orElse(null);
    }

    private boolean isKnownNode(String node) {
        return NODE_ORDER_COLLECT_ITEMS.equals(node)
                || NODE_ORDER_VALIDATE.equals(node)
                || NODE_ORDER_SUBMIT.equals(node)
                || NODE_ORDER_PAY_GUIDE.equals(node)
                || NODE_AFTER_SALE_COLLECT.equals(node)
                || NODE_AFTER_SALE_RULE.equals(node)
                || NODE_AFTER_SALE_SUBMIT.equals(node)
                || NODE_REVIEW_COLLECT.equals(node)
                || NODE_REVIEW_SUBMIT.equals(node)
                || NODE_ADDRESS_COLLECT.equals(node)
                || NODE_ADDRESS_SUBMIT.equals(node);
    }

    private String decideDispatchTarget(ConversationWorkflowInstanceDocument instance, String message) {
        String current = instance.getCurrentNode();
        if (!isKnownNode(current)) {
            ConversationWorkflowType type = instance.getType();
            if (type != null) {
                current = initialNode(type);
                instance.setCurrentNode(current);
            }
        }

        Map<String, Object> contextBefore = instance.getContext() != null ? new HashMap<>(instance.getContext()) : Map.of();
        int eventsBefore = instance.getEvents() != null ? instance.getEvents().size() : 0;

        boolean changed = false;
        ConversationWorkflowType type = instance.getType();
        String target = type != null ? decideTargetByType(instance, message) : current;
        if (target == null || target.isBlank() || !isKnownNode(target)) {
            target = NODE_UNSUPPORTED;
        }
        boolean extracted = (instance.getEvents() != null ? instance.getEvents().size() : 0) != eventsBefore
                || !(instance.getContext() != null ? instance.getContext() : Map.of()).equals(contextBefore);
        if (extracted) {
            changed = true;
        }
        if (!target.equals(instance.getCurrentNode())) {
            recordEvent(instance, NODE_DISPATCH, "reroute", "from=" + instance.getCurrentNode() + ",to=" + target);
            instance.setCurrentNode(target);
            changed = true;
        }
        if (changed) {
            instance.setUpdatedAt(Instant.now());
            conversationWorkflowRepository.save(instance);
        }
        return target;
    }

    private String decideTargetByType(ConversationWorkflowInstanceDocument instance, String message) {
        return switch (instance.getType()) {
            case ORDER_CHECKOUT -> decideOrderTarget(instance, message);
            case AFTER_SALE -> decideAfterSaleTarget(instance, message);
            case REVIEW -> decideReviewTarget(instance, message);
            case ADDRESS_CHANGE -> decideAddressTarget(instance, message);
        };
    }

    private String decideOrderTarget(ConversationWorkflowInstanceDocument instance, String message) {
        String current = instance.getCurrentNode();
        String orderNo = getContextString(instance, CTX_ORDER_NO);
        String normalized = normalizeMessage(message);
        if (NODE_ORDER_PAY_GUIDE.equals(current)) {
            return current;
        }
        if (orderNo != null && !orderNo.isBlank() && (normalized.contains("支付") || normalized.contains("去支付"))) {
            return NODE_ORDER_PAY_GUIDE;
        }

        List<String> cartItemIds = getContextStringList(instance, CTX_CART_ITEM_IDS);
        if (cartItemIds.isEmpty()) {
            Long userId = instance.getUserId();
            List<String> selected = cartSelectionService.getSelection(userId);
            if (selected != null && !selected.isEmpty()) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_CART_ITEM_IDS, List.copyOf(selected));
                recordEvent(instance, NODE_DISPATCH, "extract", "cartItemIds=selection,size=" + selected.size());
                cartItemIds = selected;
            } else {
                ShoppingCartBuyDTO cart = safeQueryCart(userId);
                List<ShoppingCartProductDTO> items = flattenCartItems(cart);
                List<String> resolved = resolveCartItemIdsFromMessage(message, items);
                if (resolved != null && !resolved.isEmpty()) {
                    if (instance.getContext() == null) {
                        instance.setContext(new HashMap<>());
                    }
                    instance.getContext().put(CTX_CART_ITEM_IDS, List.copyOf(resolved));
                    recordEvent(instance, NODE_DISPATCH, "extract", "cartItemIds=message,size=" + resolved.size());
                    cartItemIds = resolved;
                }
            }
        }

        if (cartItemIds.isEmpty()) {
            return NODE_ORDER_COLLECT_ITEMS;
        }
        if (NODE_ORDER_COLLECT_ITEMS.equals(current)) {
            return NODE_ORDER_VALIDATE;
        }
        if (NODE_ORDER_VALIDATE.equals(current)) {
            return current;
        }
        if (NODE_ORDER_SUBMIT.equals(current)) {
            return current;
        }
        return NODE_ORDER_VALIDATE;
    }

    private String decideAfterSaleTarget(ConversationWorkflowInstanceDocument instance, String message) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        if (orderCode == null || orderCode.isBlank()) {
            String extracted = extractOrderCode(message);
            if (extracted != null && !extracted.isBlank()) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_ORDER_CODE, extracted);
                recordEvent(instance, NODE_DISPATCH, "extract", "orderCode=" + extracted);
                orderCode = extracted;
            }
        }

        String reason = getContextString(instance, CTX_AFTER_SALE_REASON);
        if (reason == null || reason.isBlank()) {
            String extractedReason = extractReasonText(message, orderCode);
            if (extractedReason != null && !extractedReason.isBlank()) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_AFTER_SALE_REASON, extractedReason);
                recordEvent(instance, NODE_DISPATCH, "extract", "afterSaleReason=len=" + extractedReason.length());
                reason = extractedReason;
            }
        }

        if (ONLY_REFUND_PATTERN.matcher(message).matches()) {
            if (instance.getContext() == null) {
                instance.setContext(new HashMap<>());
            }
            instance.getContext().put(CTX_AFTER_SALE_TYPE, "ONLY_REFUND");
        }

        if (orderCode == null || orderCode.isBlank() || reason == null || reason.isBlank()) {
            return NODE_AFTER_SALE_COLLECT;
        }
        String current = instance.getCurrentNode();
        if (NODE_AFTER_SALE_SUBMIT.equals(current) || NODE_AFTER_SALE_RULE.equals(current)) {
            return current;
        }
        return NODE_AFTER_SALE_RULE;
    }

    private String decideReviewTarget(ConversationWorkflowInstanceDocument instance, String message) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        if (orderCode == null || orderCode.isBlank()) {
            String extracted = extractOrderCode(message);
            if (extracted != null && !extracted.isBlank()) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_ORDER_CODE, extracted);
                recordEvent(instance, NODE_DISPATCH, "extract", "orderCode=" + extracted);
                orderCode = extracted;
            }
        }

        Integer score = getContextInt(instance, CTX_REVIEW_SCORE);
        if (score == null) {
            Integer extractedScore = extractScore(message);
            if (extractedScore != null) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_REVIEW_SCORE, extractedScore);
                recordEvent(instance, NODE_DISPATCH, "extract", "reviewScore=" + extractedScore);
                score = extractedScore;
            }
        }

        Boolean anonymous = getContextBoolean(instance, CTX_REVIEW_ANONYMOUS);
        if (anonymous == null) {
            Boolean extractedAnonymous = extractAnonymous(message);
            if (extractedAnonymous != null) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_REVIEW_ANONYMOUS, extractedAnonymous);
                recordEvent(instance, NODE_DISPATCH, "extract", "reviewAnonymous=" + extractedAnonymous);
            }
        }

        String content = getContextString(instance, CTX_REVIEW_CONTENT);
        if (content == null || content.isBlank()) {
            String extracted = extractReviewContent(message, orderCode, score);
            if (extracted != null && !extracted.isBlank()) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_REVIEW_CONTENT, extracted);
                recordEvent(instance, NODE_DISPATCH, "extract", "reviewContent=len=" + extracted.length());
                content = extracted;
            }
        }

        if (orderCode == null || orderCode.isBlank() || score == null || content == null || content.isBlank()) {
            return NODE_REVIEW_COLLECT;
        }
        return NODE_REVIEW_SUBMIT;
    }

    private String decideAddressTarget(ConversationWorkflowInstanceDocument instance, String message) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        if (orderCode == null || orderCode.isBlank()) {
            String extracted = extractOrderCode(message);
            if (extracted != null && !extracted.isBlank()) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_ORDER_CODE, extracted);
                recordEvent(instance, NODE_DISPATCH, "extract", "orderCode=" + extracted);
                orderCode = extracted;
            }
        }

        String address = getContextString(instance, CTX_ADDRESS_TEXT);
        if (address == null || address.isBlank()) {
            String extracted = extractAddressText(message, orderCode);
            if (extracted != null && !extracted.isBlank()) {
                if (instance.getContext() == null) {
                    instance.setContext(new HashMap<>());
                }
                instance.getContext().put(CTX_ADDRESS_TEXT, extracted);
                recordEvent(instance, NODE_DISPATCH, "extract", "addressText=len=" + extracted.length());
                address = extracted;
            }
        }

        if (orderCode == null || orderCode.isBlank() || address == null || address.isBlank()) {
            return NODE_ADDRESS_COLLECT;
        }
        return NODE_ADDRESS_SUBMIT;
    }

    private String normalizeMessage(String message) {
        if (message == null) {
            return "";
        }
        return message.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    @FunctionalInterface
    private interface WorkflowNodeExecutor {
        WorkflowChatResult execute(ConversationWorkflowInstanceDocument instance, String message);
    }

    private WorkflowChatResult handleOrderWorkflow(ConversationWorkflowInstanceDocument instance, String message, boolean fastForward) {
        String node = instance.getCurrentNode();
        if (NODE_ORDER_COLLECT_ITEMS.equals(node)) {
            WorkflowChatResult r = orderCollectItems(instance, message);
            if (fastForward && NODE_ORDER_VALIDATE.equals(instance.getCurrentNode())) {
                return orderValidate(instance, message);
            }
            return r;
        }
        if (NODE_ORDER_VALIDATE.equals(node)) {
            return orderValidate(instance, message);
        }
        if (NODE_ORDER_SUBMIT.equals(node)) {
            return orderSubmit(instance, message);
        }
        if (NODE_ORDER_PAY_GUIDE.equals(node)) {
            return orderPayGuide(instance, message);
        }
        return completeWith(instance, "下单流程节点异常，已为你退出流程。", ConversationWorkflowStatus.FAILED, false);
    }

    private WorkflowChatResult orderCollectItems(ConversationWorkflowInstanceDocument instance, String message) {
        Long userId = instance.getUserId();
        ShoppingCartBuyDTO cart = safeQueryCart(userId);
        List<ShoppingCartProductDTO> items = flattenCartItems(cart);
        if (items.isEmpty()) {
            recordEvent(instance, NODE_ORDER_COLLECT_ITEMS, "empty_cart", "no_items");
            return completeWith(instance, "购物车暂无商品，无法下单。", ConversationWorkflowStatus.CANCELED, true);
        }

        List<String> selectedIds = cartSelectionService.getSelection(userId);
        if (!selectedIds.isEmpty()) {
            putContextList(instance, CTX_CART_ITEM_IDS, selectedIds);
            moveTo(instance, NODE_ORDER_VALIDATE, NODE_ORDER_COLLECT_ITEMS, "use_selection", "size=" + selectedIds.size());
            return new WorkflowChatResult("已识别到你在购物车勾选了 " + selectedIds.size() + " 个商品，继续为你校验库存与优惠信息。", true);
        }

        List<String> resolvedIds = resolveCartItemIdsFromMessage(message, items);
        if (resolvedIds.isEmpty()) {
            String prompt = buildOrderChooseItemsPrompt(items);
            recordEvent(instance, NODE_ORDER_COLLECT_ITEMS, "need_items", "unresolved");
            return new WorkflowChatResult(prompt, true);
        }

        putContextList(instance, CTX_CART_ITEM_IDS, resolvedIds);
        moveTo(instance, NODE_ORDER_VALIDATE, NODE_ORDER_COLLECT_ITEMS, "items_resolved", "size=" + resolvedIds.size());
        return new WorkflowChatResult("已识别到要下单的购物车商品，继续为你校验库存与优惠信息。", true);
    }

    private WorkflowChatResult orderValidate(ConversationWorkflowInstanceDocument instance, String message) {
        List<String> cartItemIds = getContextStringList(instance, CTX_CART_ITEM_IDS);
        if (cartItemIds.isEmpty()) {
            moveTo(instance, NODE_ORDER_COLLECT_ITEMS, NODE_ORDER_VALIDATE, "missing_items", "back");
            return new WorkflowChatResult("我还不知道你要下单哪些购物车商品。\n请回复：下单 条目ID=123，或：下单 购物车第1个。", true);
        }
        ShoppingCartBuyDTO cart = safeQueryCart(instance.getUserId());
        List<ShoppingCartProductDTO> items = flattenCartItems(cart);
        List<String> problems = validateStock(cartItemIds, items);
        if (!problems.isEmpty()) {
            recordEvent(instance, NODE_ORDER_VALIDATE, "stock_failed", String.join(" | ", problems));
            return new WorkflowChatResult("库存校验未通过：\n- " + String.join("\n- ", problems) + "\n你可以调整购物车数量后再回复“重试”。", true);
        }
        moveTo(instance, NODE_ORDER_SUBMIT, NODE_ORDER_VALIDATE, "validated", "ok");
        return new WorkflowChatResult("库存校验通过。\n请回复“确认下单”继续提交订单，或回复“取消流程”退出。", true);
    }

    private WorkflowChatResult orderSubmit(ConversationWorkflowInstanceDocument instance, String message) {
        if (!containsAny(message, List.of("确认下单", "确定下单", "提交", "确认", "ok", "OK"))) {
            if (RETRY_PATTERN.matcher(message).matches()) {
                return doOrderSubmit(instance, true);
            }
            return new WorkflowChatResult("请回复“确认下单”继续提交订单，或回复“重试”再次尝试。", false);
        }
        return doOrderSubmit(instance, false);
    }

    private WorkflowChatResult doOrderSubmit(ConversationWorkflowInstanceDocument instance, boolean fromRetry) {
        List<String> cartItemIds = getContextStringList(instance, CTX_CART_ITEM_IDS);
        if (cartItemIds.isEmpty()) {
            moveTo(instance, NODE_ORDER_COLLECT_ITEMS, NODE_ORDER_SUBMIT, "missing_items", "back");
            return new WorkflowChatResult("缺少要下单的购物车商品，请先指定：下单 条目ID=123。", true);
        }
        if (instance.getRetryCount() >= MAX_RETRY) {
            recordEvent(instance, NODE_ORDER_SUBMIT, "retry_exceeded", "max=" + MAX_RETRY);
            return completeWith(instance, "提交订单重试次数已达上限，已为你退出流程。你可以稍后再试。", ConversationWorkflowStatus.FAILED, true);
        }
        recordEvent(instance, NODE_ORDER_SUBMIT, fromRetry ? "retry_submit" : "submit", "size=" + cartItemIds.size());
        ApiResponse<String> resp = orderService.submitOrder(instance.getUserId(), cartItemIds);
        if (resp == null || !resp.isSuccess()) {
            instance.setRetryCount(instance.getRetryCount() + 1);
            instance.setUpdatedAt(Instant.now());
            conversationWorkflowRepository.save(instance);
            String err = resp != null ? resp.getMessage() : null;
            String m = err != null && !err.trim().isEmpty() ? err.trim() : "下单失败，请稍后重试";
            return new WorkflowChatResult("提交订单失败：" + m + "\n你可以回复“重试”再试一次，或回复“取消流程”退出。", true);
        }
        String orderNo = resp.getData();
        putContext(instance, CTX_ORDER_NO, orderNo);
        moveTo(instance, NODE_ORDER_PAY_GUIDE, NODE_ORDER_SUBMIT, "submitted", orderNo);
        return new WorkflowChatResult("已为你下单成功" + (orderNo != null && !orderNo.isBlank() ? "，订单号：" + orderNo : "") + "。\n接下来我可以引导你完成支付。请回复“去支付”。", true);
    }

    private WorkflowChatResult orderPayGuide(ConversationWorkflowInstanceDocument instance, String message) {
        String orderNo = getContextString(instance, CTX_ORDER_NO);
        String s = message.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        if (s.contains("取消订单") || (s.contains("取消") && s.contains("订单"))) {
            if (orderNo != null && !orderNo.isBlank()) {
                ApiResponse<Object> cancelResp = orderService.cancelOrder(instance.getUserId(), orderNo);
                boolean ok = cancelResp != null && cancelResp.isSuccess();
                recordEvent(instance, NODE_ORDER_PAY_GUIDE, "cancel_order", "ok=" + ok);
                return completeWith(instance, ok ? "已为你取消订单：" + orderNo : "取消订单失败，请在“我的订单”里操作。", ConversationWorkflowStatus.CANCELED, true);
            }
            return completeWith(instance, "已为你退出下单流程。", ConversationWorkflowStatus.CANCELED, false);
        }
        if (!s.contains("支付") && !s.contains("去支付")) {
            return new WorkflowChatResult("请回复“去支付”获取支付引导，或回复“取消订单”撤销本次下单。", false);
        }
        recordEvent(instance, NODE_ORDER_PAY_GUIDE, "pay_guide", orderNo != null ? orderNo : "no_order");
        String answer = "支付引导：\n1）打开“我的订单”找到" + (orderNo != null && !orderNo.isBlank() ? "订单号 " + orderNo : "刚提交的订单")
                + "。\n2）点击“去支付”完成付款。\n如果你想改地址/改数量，请先取消订单再重新下单。";
        return completeWith(instance, answer, ConversationWorkflowStatus.COMPLETED, false);
    }

    private WorkflowChatResult handleAfterSaleWorkflow(ConversationWorkflowInstanceDocument instance, String message) {
        String node = instance.getCurrentNode();
        if (NODE_AFTER_SALE_COLLECT.equals(node)) {
            return afterSaleCollect(instance, message);
        }
        if (NODE_AFTER_SALE_RULE.equals(node)) {
            return afterSaleRuleCheck(instance, message);
        }
        if (NODE_AFTER_SALE_SUBMIT.equals(node)) {
            return afterSaleSubmit(instance, message);
        }
        return completeWith(instance, "售后流程节点异常，已为你退出流程。", ConversationWorkflowStatus.FAILED, false);
    }

    private WorkflowChatResult afterSaleCollect(ConversationWorkflowInstanceDocument instance, String message) {
        String orderCode = extractOrderCode(message);
        if (orderCode == null || orderCode.isBlank()) {
            recordEvent(instance, NODE_AFTER_SALE_COLLECT, "need_order", "missing");
            return new WorkflowChatResult("请提供订单号，例如：申请退货 订单号=202401011234 原因：质量问题", false);
        }
        String reason = extractReasonText(message, orderCode);
        if (reason == null || reason.isBlank()) {
            putContext(instance, CTX_ORDER_CODE, orderCode);
            recordEvent(instance, NODE_AFTER_SALE_COLLECT, "need_reason", orderCode);
            return new WorkflowChatResult("已识别订单号：" + orderCode + "。\n请补充原因（例如：质量问题/不想要了），并可说明是否“仅退款”。", false);
        }

        putContext(instance, CTX_ORDER_CODE, orderCode);
        putContext(instance, CTX_AFTER_SALE_REASON, reason);
        String afterSaleType = ONLY_REFUND_PATTERN.matcher(message).matches() ? "ONLY_REFUND" : null;
        if (afterSaleType != null) {
            putContext(instance, CTX_AFTER_SALE_TYPE, afterSaleType);
        }
        moveTo(instance, NODE_AFTER_SALE_RULE, NODE_AFTER_SALE_COLLECT, "collected", orderCode);
        return new WorkflowChatResult("已收集订单号与原因，正在为你进行规则判断。", false);
    }

    private WorkflowChatResult afterSaleRuleCheck(ConversationWorkflowInstanceDocument instance, String message) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        String reason = getContextString(instance, CTX_AFTER_SALE_REASON);
        if (orderCode == null || orderCode.isBlank()) {
            moveTo(instance, NODE_AFTER_SALE_COLLECT, NODE_AFTER_SALE_RULE, "missing_order", "back");
            return new WorkflowChatResult("缺少订单号，请回复：订单号=xxxx 原因：xxxx", false);
        }
        if (reason == null || reason.isBlank()) {
            moveTo(instance, NODE_AFTER_SALE_COLLECT, NODE_AFTER_SALE_RULE, "missing_reason", "back");
            return new WorkflowChatResult("缺少售后原因，请回复：原因：质量问题/不想要了", false);
        }

        boolean qualityIssue = QUALITY_PATTERN.matcher(reason).matches();
        boolean eligible = qualityIssue;
        recordEvent(instance, NODE_AFTER_SALE_RULE, "rule_checked", "quality=" + qualityIssue + ",eligible=" + eligible);
        if (!eligible) {
            return completeWith(instance, "当前原因类型暂不支持自动退货申请。\n你可以改成“质量问题/故障/破损”等原因后再发起，或前往“我的订单”手动申请售后。", ConversationWorkflowStatus.CANCELED, false);
        }
        moveTo(instance, NODE_AFTER_SALE_SUBMIT, NODE_AFTER_SALE_RULE, "eligible", "ok");
        return new WorkflowChatResult("规则判断通过。\n请回复“确认提交售后”继续，或回复“取消流程”退出。", false);
    }

    private WorkflowChatResult afterSaleSubmit(ConversationWorkflowInstanceDocument instance, String message) {
        if (!containsAny(message, List.of("确认提交", "确认", "提交售后", "提交", "ok", "OK"))) {
            if (RETRY_PATTERN.matcher(message).matches()) {
                return doAfterSaleSubmit(instance);
            }
            return new WorkflowChatResult("请回复“确认提交售后”继续提交，或回复“取消流程”退出。", false);
        }
        return doAfterSaleSubmit(instance);
    }

    private WorkflowChatResult doAfterSaleSubmit(ConversationWorkflowInstanceDocument instance) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        String reason = getContextString(instance, CTX_AFTER_SALE_REASON);
        String type = getContextString(instance, CTX_AFTER_SALE_TYPE);
        if (orderCode == null || orderCode.isBlank() || reason == null || reason.isBlank()) {
            moveTo(instance, NODE_AFTER_SALE_COLLECT, NODE_AFTER_SALE_SUBMIT, "missing_required", "back");
            return new WorkflowChatResult("缺少订单号/原因，请重新发起：申请退货 订单号=xxx 原因=xxx", false);
        }
        if (instance.getRetryCount() >= MAX_RETRY) {
            return completeWith(instance, "售后提交重试次数已达上限，已为你退出流程。", ConversationWorkflowStatus.FAILED, false);
        }
        recordEvent(instance, NODE_AFTER_SALE_SUBMIT, "submit", orderCode);
        ApiResponse<Object> resp = orderService.applyAfterSale(instance.getUserId(), orderCode, reason, type);
        if (resp == null || !resp.isSuccess()) {
            instance.setRetryCount(instance.getRetryCount() + 1);
            instance.setUpdatedAt(Instant.now());
            conversationWorkflowRepository.save(instance);
            String err = resp != null ? resp.getMessage() : null;
            String m = err != null && !err.trim().isEmpty() ? err.trim() : "申请售后失败，请稍后重试";
            return new WorkflowChatResult("售后申请失败：" + m + "\n你可以回复“重试”再试一次，或回复“取消流程”退出。", false);
        }
        String typeLabel = "ONLY_REFUND".equals(type) ? "仅退款" : "退货退款";
        return completeWith(instance, "已为你提交" + typeLabel + "申请，订单号：" + orderCode + "。\n你可以在“我的订单”查看售后进度。", ConversationWorkflowStatus.COMPLETED, false);
    }

    private WorkflowChatResult handleReviewWorkflow(ConversationWorkflowInstanceDocument instance, String message) {
        String node = instance.getCurrentNode();
        if (NODE_REVIEW_COLLECT.equals(node)) {
            return reviewCollect(instance, message);
        }
        if (NODE_REVIEW_SUBMIT.equals(node)) {
            return reviewSubmit(instance, message);
        }
        return completeWith(instance, "评价流程节点异常，已为你退出流程。", ConversationWorkflowStatus.FAILED, false);
    }

    private WorkflowChatResult reviewCollect(ConversationWorkflowInstanceDocument instance, String message) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        if (orderCode == null || orderCode.isBlank()) {
            orderCode = extractOrderCode(message);
            if (orderCode != null && !orderCode.isBlank()) {
                putContext(instance, CTX_ORDER_CODE, orderCode);
                recordEvent(instance, NODE_REVIEW_COLLECT, "order_collected", orderCode);
            }
        }
        Integer score = extractScore(message);
        if (score != null) {
            putContext(instance, CTX_REVIEW_SCORE, score);
            recordEvent(instance, NODE_REVIEW_COLLECT, "score_collected", String.valueOf(score));
        }
        Boolean anonymous = extractAnonymous(message);
        if (anonymous != null) {
            putContext(instance, CTX_REVIEW_ANONYMOUS, anonymous);
            recordEvent(instance, NODE_REVIEW_COLLECT, "anonymous_collected", String.valueOf(anonymous));
        }
        String content = extractReviewContent(message, orderCode, score);
        if (content != null && !content.isBlank()) {
            putContext(instance, CTX_REVIEW_CONTENT, content);
            recordEvent(instance, NODE_REVIEW_COLLECT, "content_collected", "len=" + content.length());
        }

        String missing = buildReviewMissingTips(instance);
        if (missing != null) {
            return new WorkflowChatResult(missing, false);
        }
        moveTo(instance, NODE_REVIEW_SUBMIT, NODE_REVIEW_COLLECT, "collected", "ok");
        return new WorkflowChatResult("评价信息已收集。\n请回复“确认提交评价”继续，或回复“取消流程”退出。", false);
    }

    private String buildReviewMissingTips(ConversationWorkflowInstanceDocument instance) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        Integer score = getContextInt(instance, CTX_REVIEW_SCORE);
        String content = getContextString(instance, CTX_REVIEW_CONTENT);
        List<String> missing = new ArrayList<>();
        if (orderCode == null || orderCode.isBlank()) {
            missing.add("订单号");
        }
        if (score == null) {
            missing.add("评分(1~5)");
        }
        if (content == null || content.isBlank()) {
            missing.add("评价内容");
        }
        if (missing.isEmpty()) {
            return null;
        }
        return "请补充：" + String.join("、", missing) + "。\n示例：评价 订单号=202401011234 评分=5 内容=很好用 匿名";
    }

    private WorkflowChatResult reviewSubmit(ConversationWorkflowInstanceDocument instance, String message) {
        if (!containsAny(message, List.of("确认提交", "确认", "提交评价", "提交", "ok", "OK"))) {
            if (RETRY_PATTERN.matcher(message).matches()) {
                return doReviewSubmit(instance);
            }
            return new WorkflowChatResult("请回复“确认提交评价”继续提交，或回复“取消流程”退出。", false);
        }
        return doReviewSubmit(instance);
    }

    private WorkflowChatResult doReviewSubmit(ConversationWorkflowInstanceDocument instance) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        Integer score = getContextInt(instance, CTX_REVIEW_SCORE);
        String content = getContextString(instance, CTX_REVIEW_CONTENT);
        Boolean anonymous = getContextBoolean(instance, CTX_REVIEW_ANONYMOUS);
        if (orderCode == null || orderCode.isBlank() || score == null || content == null || content.isBlank()) {
            moveTo(instance, NODE_REVIEW_COLLECT, NODE_REVIEW_SUBMIT, "missing_required", "back");
            return new WorkflowChatResult("评价信息不完整，请按示例补充：评价 订单号=xxx 评分=5 内容=很好用 匿名", false);
        }
        if (instance.getRetryCount() >= MAX_RETRY) {
            return completeWith(instance, "评价提交重试次数已达上限，已为你退出流程。", ConversationWorkflowStatus.FAILED, false);
        }
        recordEvent(instance, NODE_REVIEW_SUBMIT, "submit", orderCode);
        ApiResponse<Object> resp = orderService.submitOrderReview(instance.getUserId(), orderCode, score, content, anonymous, List.of(), List.of());
        if (resp == null || !resp.isSuccess()) {
            instance.setRetryCount(instance.getRetryCount() + 1);
            instance.setUpdatedAt(Instant.now());
            conversationWorkflowRepository.save(instance);
            String err = resp != null ? resp.getMessage() : null;
            String m = err != null && !err.trim().isEmpty() ? err.trim() : "提交评价失败，请稍后重试";
            return new WorkflowChatResult("提交评价失败：" + m + "\n你可以回复“重试”再试一次，或回复“取消流程”退出。", false);
        }
        return completeWith(instance, "评价提交成功，感谢你的反馈！", ConversationWorkflowStatus.COMPLETED, false);
    }

    private WorkflowChatResult handleAddressWorkflow(ConversationWorkflowInstanceDocument instance, String message) {
        String node = instance.getCurrentNode();
        if (NODE_ADDRESS_COLLECT.equals(node)) {
            return addressCollect(instance, message);
        }
        if (NODE_ADDRESS_SUBMIT.equals(node)) {
            return addressSubmit(instance, message);
        }
        return completeWith(instance, "改地址流程节点异常，已为你退出流程。", ConversationWorkflowStatus.FAILED, false);
    }

    private WorkflowChatResult addressCollect(ConversationWorkflowInstanceDocument instance, String message) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        if (orderCode == null || orderCode.isBlank()) {
            orderCode = extractOrderCode(message);
            if (orderCode != null && !orderCode.isBlank()) {
                putContext(instance, CTX_ORDER_CODE, orderCode);
                recordEvent(instance, NODE_ADDRESS_COLLECT, "order_collected", orderCode);
            }
        }
        String address = extractAddressText(message, orderCode);
        if (address != null && !address.isBlank()) {
            putContext(instance, CTX_ADDRESS_TEXT, address);
            recordEvent(instance, NODE_ADDRESS_COLLECT, "address_collected", "len=" + address.length());
        }

        String missing = buildAddressMissingTips(instance);
        if (missing != null) {
            return new WorkflowChatResult(missing, false);
        }
        moveTo(instance, NODE_ADDRESS_SUBMIT, NODE_ADDRESS_COLLECT, "collected", "ok");
        return new WorkflowChatResult("已收集订单号与新地址。\n请回复“确认提交改地址”继续，或回复“取消流程”退出。", false);
    }

    private String buildAddressMissingTips(ConversationWorkflowInstanceDocument instance) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        String address = getContextString(instance, CTX_ADDRESS_TEXT);
        List<String> missing = new ArrayList<>();
        if (orderCode == null || orderCode.isBlank()) {
            missing.add("订单号");
        }
        if (address == null || address.isBlank()) {
            missing.add("新地址(收件人/电话/详细地址)");
        }
        if (missing.isEmpty()) {
            return null;
        }
        return "请补充：" + String.join("、", missing) + "。\n示例：改地址 订单号=202401011234 新地址=张三 13800000000 上海市浦东新区XX路88号";
    }

    private WorkflowChatResult addressSubmit(ConversationWorkflowInstanceDocument instance, String message) {
        if (!containsAny(message, List.of("确认提交", "确认", "提交改地址", "改地址", "ok", "OK"))) {
            if (RETRY_PATTERN.matcher(message).matches()) {
                return doAddressSubmit(instance);
            }
            return new WorkflowChatResult("请回复“确认提交改地址”继续提交，或回复“取消流程”退出。", false);
        }
        return doAddressSubmit(instance);
    }

    private WorkflowChatResult doAddressSubmit(ConversationWorkflowInstanceDocument instance) {
        String orderCode = getContextString(instance, CTX_ORDER_CODE);
        String address = getContextString(instance, CTX_ADDRESS_TEXT);
        if (orderCode == null || orderCode.isBlank() || address == null || address.isBlank()) {
            moveTo(instance, NODE_ADDRESS_COLLECT, NODE_ADDRESS_SUBMIT, "missing_required", "back");
            return new WorkflowChatResult("改地址信息不完整，请按示例补充：改地址 订单号=xxx 新地址=...", false);
        }
        WorkOrderDocument ticket = new WorkOrderDocument();
        ticket.setUserId(instance.getUserId());
        ticket.setSessionId(instance.getSessionId());
        ticket.setType(WorkOrderType.ADDRESS_CHANGE);
        ticket.setStatus(WorkOrderStatus.SUBMITTED);
        ticket.setOrderCode(orderCode);
        ticket.setPayload(address);
        ticket.setCreatedAt(Instant.now());
        ticket.setUpdatedAt(Instant.now());
        WorkOrderDocument saved = workOrderRepository.save(ticket);
        String ticketId = saved != null ? saved.getId() : null;
        putContext(instance, CTX_TICKET_ID, ticketId);
        recordEvent(instance, NODE_ADDRESS_SUBMIT, "ticket_created", ticketId != null ? ticketId : "null");
        String answer = "已为你提交改地址工单" + (ticketId != null ? "，工单号：" + ticketId : "") + "。\n处理完成后会在订单详情里更新收货地址。";
        return completeWith(instance, answer, ConversationWorkflowStatus.COMPLETED, false);
    }

    private WorkflowChatResult cancelWorkflow(ConversationWorkflowInstanceDocument instance, String message) {
        if (instance.getType() == ConversationWorkflowType.ORDER_CHECKOUT) {
            String orderNo = getContextString(instance, CTX_ORDER_NO);
            if (orderNo != null && !orderNo.isBlank()) {
                ApiResponse<Object> cancelResp = orderService.cancelOrder(instance.getUserId(), orderNo);
                boolean ok = cancelResp != null && cancelResp.isSuccess();
                recordEvent(instance, "CANCEL", "cancel_order", "ok=" + ok);
                return completeWith(instance, ok ? "已为你取消订单：" + orderNo : "订单已生成但取消失败，你可以在“我的订单”手动取消。", ConversationWorkflowStatus.CANCELED, false);
            }
        }
        if (instance.getType() == ConversationWorkflowType.ADDRESS_CHANGE) {
            String ticketId = getContextString(instance, CTX_TICKET_ID);
            if (ticketId != null && !ticketId.isBlank()) {
                workOrderRepository.findById(ticketId).ifPresent(ticket -> {
                    ticket.setStatus(WorkOrderStatus.CANCELED);
                    ticket.setUpdatedAt(Instant.now());
                    workOrderRepository.save(ticket);
                });
                recordEvent(instance, "CANCEL", "cancel_ticket", ticketId);
            }
        }
        recordEvent(instance, "CANCEL", "cancel_flow", message);
        instance.setStatus(ConversationWorkflowStatus.CANCELED);
        instance.setUpdatedAt(Instant.now());
        conversationWorkflowRepository.save(instance);
        return new WorkflowChatResult("已为你退出当前流程。", false);
    }

    private WorkflowChatResult completeWith(
            ConversationWorkflowInstanceDocument instance,
            String answer,
            ConversationWorkflowStatus status,
            boolean includeCart
    ) {
        instance.setStatus(status);
        instance.setUpdatedAt(Instant.now());
        recordEvent(instance, "END", "status", status.name());
        conversationWorkflowRepository.save(instance);
        return new WorkflowChatResult(answer, includeCart);
    }

    private void moveTo(ConversationWorkflowInstanceDocument instance, String nextNode, String currentNode, String action, String message) {
        instance.setCurrentNode(nextNode);
        instance.setUpdatedAt(Instant.now());
        recordEvent(instance, currentNode, action, message);
        conversationWorkflowRepository.save(instance);
    }

    private void recordEvent(ConversationWorkflowInstanceDocument instance, String node, String action, String message) {
        if (instance.getEvents() == null) {
            instance.setEvents(new ArrayList<>());
        }
        ConversationWorkflowEvent e = new ConversationWorkflowEvent();
        e.setAt(Instant.now());
        e.setNode(node);
        e.setAction(action);
        e.setMessage(message);
        instance.getEvents().add(e);
        if (instance.getEvents().size() > MAX_EVENTS) {
            instance.setEvents(new ArrayList<>(instance.getEvents().subList(instance.getEvents().size() - MAX_EVENTS, instance.getEvents().size())));
        }
    }

    private void putContext(ConversationWorkflowInstanceDocument instance, String key, Object value) {
        if (instance.getContext() == null) {
            instance.setContext(new HashMap<>());
        }
        instance.getContext().put(key, value);
        instance.setUpdatedAt(Instant.now());
        conversationWorkflowRepository.save(instance);
    }

    private void putContextList(ConversationWorkflowInstanceDocument instance, String key, List<String> values) {
        putContext(instance, key, values == null ? List.of() : List.copyOf(values));
    }

    private String getContextString(ConversationWorkflowInstanceDocument instance, String key) {
        if (instance.getContext() == null) {
            return null;
        }
        Object v = instance.getContext().get(key);
        return v != null ? String.valueOf(v) : null;
    }

    private Integer getContextInt(ConversationWorkflowInstanceDocument instance, String key) {
        if (instance.getContext() == null) {
            return null;
        }
        Object v = instance.getContext().get(key);
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof String s && s.trim().matches("\\d+")) {
            return Integer.parseInt(s.trim());
        }
        return null;
    }

    private Boolean getContextBoolean(ConversationWorkflowInstanceDocument instance, String key) {
        if (instance.getContext() == null) {
            return null;
        }
        Object v = instance.getContext().get(key);
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof String s) {
            String n = s.trim().toLowerCase(Locale.ROOT);
            if ("true".equals(n)) {
                return true;
            }
            if ("false".equals(n)) {
                return false;
            }
        }
        return null;
    }

    private List<String> getContextStringList(ConversationWorkflowInstanceDocument instance, String key) {
        if (instance.getContext() == null) {
            return List.of();
        }
        Object v = instance.getContext().get(key);
        if (v instanceof List<?> list) {
            List<String> ids = new ArrayList<>();
            for (Object item : list) {
                if (item == null) {
                    continue;
                }
                String s = String.valueOf(item).trim();
                if (!s.isEmpty()) {
                    ids.add(s);
                }
            }
            return ids;
        }
        return List.of();
    }

    private ShoppingCartBuyDTO safeQueryCart(Long userId) {
        try {
            return cartService.queryCart(userId);
        } catch (Exception e) {
            log.warn("workflow.cart.query_failed, userId={}", userId, e);
            return null;
        }
    }

    private List<ShoppingCartProductDTO> flattenCartItems(ShoppingCartBuyDTO cart) {
        if (cart == null || cart.getCouponGroupProductWebEntityList() == null) {
            return List.of();
        }
        List<ShoppingCartProductDTO> items = new ArrayList<>();
        for (CouponGroupProductDTO group : cart.getCouponGroupProductWebEntityList()) {
            if (group == null || group.getShoppingCartList() == null) {
                continue;
            }
            for (ShoppingCartProductDTO item : group.getShoppingCartList()) {
                if (item != null) {
                    items.add(item);
                }
            }
        }
        return items;
    }

    private List<String> resolveCartItemIdsFromMessage(String message, List<ShoppingCartProductDTO> items) {
        List<String> ids = new ArrayList<>();
        Matcher idMatcher = CART_ITEM_ID_PATTERN.matcher(message);
        while (idMatcher.find()) {
            String id = idMatcher.group(1);
            if (id != null && !id.isBlank()) {
                ids.add(id.trim());
            }
        }
        List<Integer> ordinals = extractOrdinals(message);
        for (Integer ord : ordinals) {
            int idx = ord != null ? ord - 1 : -1;
            if (idx >= 0 && idx < items.size()) {
                ShoppingCartProductDTO item = items.get(idx);
                if (item != null && item.getId() != null) {
                    ids.add(String.valueOf(item.getId()));
                }
            }
        }
        if (!ids.isEmpty()) {
            return distinct(ids);
        }
        if (items.size() == 1 && items.get(0) != null && items.get(0).getId() != null) {
            return List.of(String.valueOf(items.get(0).getId()));
        }
        return List.of();
    }

    private List<Integer> extractOrdinals(String message) {
        if (message == null || message.isBlank()) {
            return List.of();
        }
        Matcher matcher = ORDINAL_PATTERN.matcher(message);
        List<Integer> list = new ArrayList<>();
        while (matcher.find()) {
            String raw = matcher.group(1);
            Integer v = parseOrdinal(raw);
            if (v != null && v > 0) {
                list.add(v);
            }
        }
        return distinctInt(list);
    }

    private Integer parseOrdinal(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim();
        if (s.matches("\\d+")) {
            return Integer.parseInt(s);
        }
        return switch (s) {
            case "一" -> 1;
            case "二" -> 2;
            case "三" -> 3;
            case "四" -> 4;
            case "五" -> 5;
            case "六" -> 6;
            case "七" -> 7;
            case "八" -> 8;
            case "九" -> 9;
            case "十" -> 10;
            default -> null;
        };
    }

    private List<String> validateStock(List<String> cartItemIds, List<ShoppingCartProductDTO> items) {
        Map<String, ShoppingCartProductDTO> byId = new HashMap<>();
        for (ShoppingCartProductDTO item : items) {
            if (item != null && item.getId() != null) {
                byId.put(String.valueOf(item.getId()), item);
            }
        }
        List<String> problems = new ArrayList<>();
        for (String id : cartItemIds) {
            ShoppingCartProductDTO item = byId.get(id);
            if (item == null) {
                problems.add("未找到购物车条目ID=" + id);
                continue;
            }
            Integer stock = item.getStock();
            Integer quantity = item.getQuantity();
            if (stock != null && quantity != null && stock < quantity) {
                String name = item.getProductName() != null && !item.getProductName().isBlank() ? item.getProductName().trim() : "商品";
                problems.add(name + " 库存不足（库存" + stock + "，需要" + quantity + "）");
            }
        }
        return problems;
    }

    private String buildOrderChooseItemsPrompt(List<ShoppingCartProductDTO> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("我已进入下单流程，但你还没有指定要下单的购物车商品。\n");
        sb.append("你可以这样说：\n");
        sb.append("1）下单 购物车第1个\n");
        sb.append("2）下单 条目ID=123\n");
        sb.append("当前购物车条目：\n");
        for (int i = 0; i < items.size(); i++) {
            ShoppingCartProductDTO item = items.get(i);
            if (item == null) {
                continue;
            }
            String name = item.getProductName() != null ? item.getProductName() : "商品";
            String id = item.getId() != null ? String.valueOf(item.getId()) : "unknown";
            Integer q = item.getQuantity() != null ? item.getQuantity() : 0;
            sb.append(i + 1).append("）").append(name).append("  条目ID=").append(id).append("  数量=").append(q).append("\n");
        }
        return sb.toString();
    }

    private String extractOrderCode(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        Matcher m = ORDER_CODE_PATTERN.matcher(message);
        if (m.find()) {
            String code = m.group(1);
            return code != null ? code.trim() : null;
        }
        return null;
    }

    private Integer extractScore(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        Matcher m = SCORE_PATTERN.matcher(message);
        if (m.find()) {
            return Integer.parseInt(m.group(1));
        }
        Matcher pure = PURE_SCORE_PATTERN.matcher(message);
        if (pure.matches()) {
            return Integer.parseInt(pure.group(1));
        }
        return null;
    }

    private Boolean extractAnonymous(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        if (!ANONYMOUS_PATTERN.matcher(message).matches()) {
            return null;
        }
        String s = message.replaceAll("\\s+", "");
        if (s.contains("不匿名") || s.contains("实名")) {
            return false;
        }
        if (s.contains("匿名")) {
            return true;
        }
        return null;
    }

    private String extractReasonText(String message, String orderCode) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String s = message;
        if (orderCode != null && !orderCode.isBlank()) {
            s = s.replace(orderCode, "");
        }
        s = s.replaceAll("订单号\\s*[:=：]?\\s*[A-Za-z0-9_-]{6,}", "");
        s = s.replaceAll("申请(退货|退款|售后)|退货|退款|售后|仅退款|退货退款", "");
        s = s.replaceAll("原因\\s*[:=：]?", "");
        String cleaned = s.trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private String extractReviewContent(String message, String orderCode, Integer score) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String s = message;
        if (orderCode != null && !orderCode.isBlank()) {
            s = s.replace(orderCode, "");
        }
        s = s.replaceAll("订单号\\s*[:=：]?\\s*[A-Za-z0-9_-]{6,}", "");
        s = s.replaceAll("(评分|打分|分数|score)\\s*[:=：]?\\s*[1-5]", "");
        s = s.replaceAll("评价|评论|晒单|匿名|不匿名|实名", "");
        s = s.replaceAll("(内容|文案)\\s*[:=：]?", "");
        String cleaned = s.trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (score != null && cleaned.length() == 1 && cleaned.matches("[1-5]")) {
            return null;
        }
        return cleaned;
    }

    private String extractAddressText(String message, String orderCode) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String s = message;
        if (orderCode != null && !orderCode.isBlank()) {
            s = s.replace(orderCode, "");
        }
        s = s.replaceAll("订单号\\s*[:=：]?\\s*[A-Za-z0-9_-]{6,}", "");
        s = s.replaceAll("改地址|修改地址|更换地址|收货地址|改收货地址", "");
        s = s.replaceAll("(新地址|地址)\\s*[:=：]?", "");
        String cleaned = s.trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private boolean containsAny(String message, List<String> keywords) {
        if (message == null || message.isBlank() || keywords == null || keywords.isEmpty()) {
            return false;
        }
        String s = message.replaceAll("\\s+", "");
        for (String k : keywords) {
            if (k == null || k.isBlank()) {
                continue;
            }
            if (s.contains(k.replaceAll("\\s+", ""))) {
                return true;
            }
        }
        return false;
    }

    private List<String> distinct(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            if (id == null) {
                continue;
            }
            String v = id.trim();
            if (v.isEmpty()) {
                continue;
            }
            if (!out.contains(v)) {
                out.add(v);
            }
        }
        return out;
    }

    private List<Integer> distinctInt(List<Integer> nums) {
        if (nums == null || nums.isEmpty()) {
            return List.of();
        }
        List<Integer> out = new ArrayList<>();
        for (Integer n : nums) {
            if (n == null) {
                continue;
            }
            if (!out.contains(n)) {
                out.add(n);
            }
        }
        return out;
    }
}
