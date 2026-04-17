package cn.net.susan.sra.workflow;

import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.service.CartSelectionService;
import cn.net.susan.sra.service.CartService;
import cn.net.susan.sra.service.OrderService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationWorkflowServiceTest {

    @Mock
    private ConversationWorkflowRepository conversationWorkflowRepository;

    @Mock
    private WorkOrderRepository workOrderRepository;

    @Mock
    private CartService cartService;

    @Mock
    private CartSelectionService cartSelectionService;

    @Mock
    private OrderService orderService;

    @Test
    void shouldPromptChooseItems_whenStartOrderWorkflowAndNoSelectionAndMultipleItems() {
        when(conversationWorkflowRepository.findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(
                anyString(), anyLong(), any(ConversationWorkflowStatus.class)
        )).thenReturn(Optional.empty());
        when(conversationWorkflowRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(cartSelectionService.getSelection(1L)).thenReturn(List.of());
        when(cartService.queryCart(1L)).thenReturn(buildCartWithItems(
                buildCartItem(11L, "A", 2, 10),
                buildCartItem(22L, "B", 1, 10)
        ));

        ConversationWorkflowService service = new ConversationWorkflowService(
                conversationWorkflowRepository,
                workOrderRepository,
                cartService,
                cartSelectionService,
                orderService
        );

        Optional<WorkflowChatResult> result = service.tryHandle("s1", 1L, "我要下单");
        assertTrue(result.isPresent());
        assertTrue(result.get().isIncludeCart());
        assertTrue(result.get().getAnswer().contains("还没有指定"));
    }

    @Test
    void shouldMoveToValidate_whenUserProvidesOrdinalInOrderWorkflow() {
        ConversationWorkflowInstanceDocument instance = new ConversationWorkflowInstanceDocument();
        instance.setSessionId("s1");
        instance.setUserId(1L);
        instance.setType(ConversationWorkflowType.ORDER_CHECKOUT);
        instance.setStatus(ConversationWorkflowStatus.ACTIVE);
        instance.setCurrentNode("ORDER_COLLECT_ITEMS");
        instance.setContext(new java.util.HashMap<>());
        instance.setEvents(new java.util.ArrayList<>());
        instance.setCreatedAt(Instant.now());
        instance.setUpdatedAt(Instant.now());

        when(conversationWorkflowRepository.findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(
                "s1", 1L, ConversationWorkflowStatus.ACTIVE
        )).thenReturn(Optional.of(instance));
        when(conversationWorkflowRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(cartSelectionService.getSelection(1L)).thenReturn(List.of());
        when(cartService.queryCart(1L)).thenReturn(buildCartWithItems(buildCartItem(11L, "A", 2, 10)));

        ConversationWorkflowService service = new ConversationWorkflowService(
                conversationWorkflowRepository,
                workOrderRepository,
                cartService,
                cartSelectionService,
                orderService
        );

        Optional<WorkflowChatResult> result = service.tryHandle("s1", 1L, "下单 购物车第1个");
        assertTrue(result.isPresent());
        assertEquals("ORDER_VALIDATE", instance.getCurrentNode());
        assertTrue(result.get().isIncludeCart());
    }

    @Test
    void shouldFailStockValidation_whenStockInsufficient() {
        ConversationWorkflowInstanceDocument instance = new ConversationWorkflowInstanceDocument();
        instance.setSessionId("s1");
        instance.setUserId(1L);
        instance.setType(ConversationWorkflowType.ORDER_CHECKOUT);
        instance.setStatus(ConversationWorkflowStatus.ACTIVE);
        instance.setCurrentNode("ORDER_VALIDATE");
        instance.setContext(new java.util.HashMap<>(java.util.Map.of("cartItemIds", List.of("11"))));
        instance.setEvents(new java.util.ArrayList<>());
        instance.setCreatedAt(Instant.now());
        instance.setUpdatedAt(Instant.now());

        when(conversationWorkflowRepository.findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(
                "s1", 1L, ConversationWorkflowStatus.ACTIVE
        )).thenReturn(Optional.of(instance));
        when(cartService.queryCart(1L)).thenReturn(buildCartWithItems(buildCartItem(11L, "A", 5, 1)));

        ConversationWorkflowService service = new ConversationWorkflowService(
                conversationWorkflowRepository,
                workOrderRepository,
                cartService,
                cartSelectionService,
                orderService
        );

        Optional<WorkflowChatResult> result = service.tryHandle("s1", 1L, "继续");
        assertTrue(result.isPresent());
        assertTrue(result.get().getAnswer().contains("库存不足"));
        assertTrue(result.get().isIncludeCart());
    }

    @Test
    void shouldCreateWorkOrder_whenSubmitAddressChange() {
        ConversationWorkflowInstanceDocument instance = new ConversationWorkflowInstanceDocument();
        instance.setSessionId("s1");
        instance.setUserId(1L);
        instance.setType(ConversationWorkflowType.ADDRESS_CHANGE);
        instance.setStatus(ConversationWorkflowStatus.ACTIVE);
        instance.setCurrentNode("ADDRESS_SUBMIT");
        instance.setContext(new java.util.HashMap<>(java.util.Map.of(
                "orderCode", "ORDER123",
                "addressText", "张三 13800000000 上海市浦东新区XX路88号"
        )));
        instance.setEvents(new java.util.ArrayList<>());
        instance.setCreatedAt(Instant.now());
        instance.setUpdatedAt(Instant.now());

        when(conversationWorkflowRepository.findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(
                "s1", 1L, ConversationWorkflowStatus.ACTIVE
        )).thenReturn(Optional.of(instance));
        when(conversationWorkflowRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        when(workOrderRepository.save(any())).thenAnswer(inv -> {
            WorkOrderDocument d = inv.getArgument(0);
            d.setId("T1");
            return d;
        });

        ConversationWorkflowService service = new ConversationWorkflowService(
                conversationWorkflowRepository,
                workOrderRepository,
                cartService,
                cartSelectionService,
                orderService
        );

        Optional<WorkflowChatResult> result = service.tryHandle("s1", 1L, "确认提交改地址");
        assertTrue(result.isPresent());
        assertTrue(result.get().getAnswer().contains("工单号"));
        assertEquals(ConversationWorkflowStatus.COMPLETED, instance.getStatus());

        ArgumentCaptor<WorkOrderDocument> captor = ArgumentCaptor.forClass(WorkOrderDocument.class);
        verify(workOrderRepository).save(captor.capture());
        WorkOrderDocument saved = captor.getValue();
        assertEquals("ORDER123", saved.getOrderCode());
        assertEquals(WorkOrderType.ADDRESS_CHANGE, saved.getType());
        assertEquals(WorkOrderStatus.SUBMITTED, saved.getStatus());
        assertNotNull(saved.getPayload());
    }

    @Test
    void shouldSubmitAfterSale_whenQualityIssueAndConfirmed() {
        ConversationWorkflowInstanceDocument instance = new ConversationWorkflowInstanceDocument();
        instance.setSessionId("s1");
        instance.setUserId(1L);
        instance.setType(ConversationWorkflowType.AFTER_SALE);
        instance.setStatus(ConversationWorkflowStatus.ACTIVE);
        instance.setCurrentNode("AFTER_SALE_SUBMIT");
        instance.setContext(new java.util.HashMap<>(java.util.Map.of(
                "orderCode", "ORDER123",
                "afterSaleReason", "质量问题"
        )));
        instance.setEvents(new java.util.ArrayList<>());
        instance.setCreatedAt(Instant.now());
        instance.setUpdatedAt(Instant.now());

        when(conversationWorkflowRepository.findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(
                "s1", 1L, ConversationWorkflowStatus.ACTIVE
        )).thenReturn(Optional.of(instance));
        when(conversationWorkflowRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(orderService.applyAfterSale(1L, "ORDER123", "质量问题", null)).thenReturn(ApiResponse.ok(Boolean.TRUE));

        ConversationWorkflowService service = new ConversationWorkflowService(
                conversationWorkflowRepository,
                workOrderRepository,
                cartService,
                cartSelectionService,
                orderService
        );

        Optional<WorkflowChatResult> result = service.tryHandle("s1", 1L, "确认提交售后");
        assertTrue(result.isPresent());
        assertTrue(result.get().getAnswer().contains("已为你提交"));
        assertEquals(ConversationWorkflowStatus.COMPLETED, instance.getStatus());
    }

    private ShoppingCartBuyDTO buildCartWithItems(ShoppingCartProductDTO... items) {
        ShoppingCartBuyDTO cart = new ShoppingCartBuyDTO();
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(java.util.Arrays.asList(items));
        cart.setCouponGroupProductWebEntityList(List.of(group));
        return cart;
    }

    private ShoppingCartProductDTO buildCartItem(Long id, String name, int quantity, int stock) {
        ShoppingCartProductDTO item = new ShoppingCartProductDTO();
        item.setId(id);
        item.setProductName(name);
        item.setQuantity(quantity);
        item.setStock(stock);
        return item;
    }
}
