package cn.net.susan.sra.workflow;

import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.service.CartSelectionService;
import cn.net.susan.sra.service.CartService;
import cn.net.susan.sra.service.OrderService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationWorkflowGraphDispatchTest {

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
    void shouldExtractCartItemsAndRouteToValidate_whenInGraphAndUserProvidesOrdinal() {
        ConversationWorkflowInstanceDocument instance = new ConversationWorkflowInstanceDocument();
        instance.setId("I1");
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
        when(cartService.queryCart(1L)).thenReturn(buildCartWithItems(buildCartItem(11L, "A", 1, 10)));

        ConversationWorkflowService service = new ConversationWorkflowService(
                conversationWorkflowRepository,
                workOrderRepository,
                cartService,
                cartSelectionService,
                orderService
        );

        Optional<WorkflowChatResult> result = service.tryHandle("s1", 1L, "下单 购物车第1个");
        assertTrue(result.isPresent());
        assertEquals("ORDER_SUBMIT", instance.getCurrentNode());
        assertTrue(result.get().getAnswer().contains("库存校验通过"));
    }

    @Test
    void shouldExtractOrderAndAddressAndRouteToSubmit_whenInGraphAndMessageContainsBoth() {
        ConversationWorkflowInstanceDocument instance = new ConversationWorkflowInstanceDocument();
        instance.setId("A1");
        instance.setSessionId("s1");
        instance.setUserId(1L);
        instance.setType(ConversationWorkflowType.ADDRESS_CHANGE);
        instance.setStatus(ConversationWorkflowStatus.ACTIVE);
        instance.setCurrentNode("ADDRESS_COLLECT");
        instance.setContext(new java.util.HashMap<>());
        instance.setEvents(new java.util.ArrayList<>());
        instance.setCreatedAt(Instant.now());
        instance.setUpdatedAt(Instant.now());

        when(conversationWorkflowRepository.findFirstBySessionIdAndUserIdAndStatusOrderByUpdatedAtDesc(
                "s1", 1L, ConversationWorkflowStatus.ACTIVE
        )).thenReturn(Optional.of(instance));
        when(conversationWorkflowRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ConversationWorkflowService service = new ConversationWorkflowService(
                conversationWorkflowRepository,
                workOrderRepository,
                cartService,
                cartSelectionService,
                orderService
        );

        Optional<WorkflowChatResult> result = service.tryHandle("s1", 1L, "把订单号=ORDER123 收货地址改成：张三 13800000000 上海市浦东新区XX路88号");
        assertTrue(result.isPresent());
        assertEquals("ADDRESS_SUBMIT", instance.getCurrentNode());
        assertTrue(result.get().getAnswer().contains("确认提交改地址"));
    }

    private ShoppingCartProductDTO buildCartItem(Long itemId, String name, int count, int stock) {
        ShoppingCartProductDTO item = new ShoppingCartProductDTO();
        item.setId(itemId);
        item.setProductName(name);
        item.setQuantity(count);
        item.setStock(stock);
        return item;
    }

    private ShoppingCartBuyDTO buildCartWithItems(ShoppingCartProductDTO... items) {
        ShoppingCartBuyDTO cart = new ShoppingCartBuyDTO();
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(java.util.Arrays.asList(items));
        cart.setCouponGroupProductWebEntityList(List.of(group));
        return cart;
    }
}
