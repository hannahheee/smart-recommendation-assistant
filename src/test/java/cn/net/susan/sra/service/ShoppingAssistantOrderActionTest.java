package cn.net.susan.sra.service;

import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.tool.CartTools;
import cn.net.susan.sra.tool.OrderTools;
import cn.net.susan.sra.tool.ProductTools;
import java.util.Map;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.VectorStore;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/**
 * 业务服务：ShoppingAssistantOrderActionTest
 */
class ShoppingAssistantOrderActionTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock
    private VectorStore vectorStore;

    @Mock
    private RagService ragService;

    @Mock
    private PromptService promptService;

    @Mock
    private ProductTools productTools;

    @Mock
    private CartTools cartTools;

    @Mock
    private OrderTools orderTools;

    @Test
    void handleOrderAction_shouldSubmitByKeyword_whenSelectionEmptyAndKeywordMatches() {
        ShoppingAssistantService service = new ShoppingAssistantService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools);

        ShoppingCartProductDTO item = new ShoppingCartProductDTO();
        item.setId(10L);
        item.setProductId(1001L);
        item.setProductName("小米笔记本 Pro 14");
        item.setQuantity(1);
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(item));
        ShoppingCartBuyDTO cart = new ShoppingCartBuyDTO();
        cart.setCouponGroupProductWebEntityList(List.of(group));

        when(orderTools.submitOrderFromSelectedCartItemsDetailed(1L))
                .thenReturn(ApiResponse.fail("EMPTY_CART_SELECTION", "你还没有选择要下单的购物车商品，请先在购物车页面勾选"));
        when(cartTools.queryShoppingCart(1L)).thenReturn(cart);
        when(orderTools.submitOrderDetailed(1L, List.of("10"))).thenReturn(ApiResponse.ok("ORDER123"));

        String answer = service.handleOrderAction(1L, "现在购物车中的小米笔记本可以直接下单了");

        assertTrue(answer.contains("下单成功"));
        assertTrue(answer.contains("ORDER123"));
        verify(orderTools).submitOrderDetailed(eq(1L), eq(List.of("10")));
    }

    @Test
    void handleOrderAction_shouldSubmitAll_whenUserSaysAllCartItems() {
        ShoppingAssistantService service = new ShoppingAssistantService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools);

        ShoppingCartProductDTO item1 = new ShoppingCartProductDTO();
        item1.setId(10L);
        item1.setProductName("小米笔记本");
        ShoppingCartProductDTO item2 = new ShoppingCartProductDTO();
        item2.setId(11L);
        item2.setProductName("无线鼠标");
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(item1, item2));
        ShoppingCartBuyDTO cart = new ShoppingCartBuyDTO();
        cart.setCouponGroupProductWebEntityList(List.of(group));

        when(orderTools.submitOrderFromSelectedCartItemsDetailed(1L))
                .thenReturn(ApiResponse.fail("EMPTY_CART_SELECTION", "你还没有选择要下单的购物车商品，请先在购物车页面勾选"));
        when(cartTools.queryShoppingCart(1L)).thenReturn(cart);
        when(orderTools.submitOrderDetailed(1L, List.of("10", "11"))).thenReturn(ApiResponse.ok("ORDER999"));

        String answer = service.handleOrderAction(1L, "购物车全部下单");

        assertTrue(answer.contains("下单成功"));
        assertTrue(answer.contains("ORDER999"));
        verify(orderTools).submitOrderDetailed(eq(1L), eq(List.of("10", "11")));
    }

    @Test
    void handleOrderAction_shouldCancelOrder_whenUserAsksCancelWithOrderNo() {
        ShoppingAssistantService service = new ShoppingAssistantService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools);
        when(orderTools.cancelOrderDetailed(1L, "ORDER123")).thenReturn(ApiResponse.ok(Map.of("ok", true)));

        String answer = service.handleOrderAction(1L, "取消订单 ORDER123");

        assertTrue(answer.contains("取消订单"));
        assertTrue(answer.contains("ORDER123"));
        verify(orderTools).cancelOrderDetailed(1L, "ORDER123");
    }

    @Test
    void handleOrderAction_shouldReceiveOrder_whenUserAsksReceiveWithOrderNo() {
        ShoppingAssistantService service = new ShoppingAssistantService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools);
        when(orderTools.receiveOrderDetailed(1L, "ORDER123")).thenReturn(ApiResponse.ok(Map.of("ok", true)));

        String answer = service.handleOrderAction(1L, "确认收货 订单 ORDER123");

        assertTrue(answer.contains("确认收货"));
        assertTrue(answer.contains("ORDER123"));
        verify(orderTools).receiveOrderDetailed(1L, "ORDER123");
    }

    @Test
    void handleOrderAction_shouldAskForOrderNo_whenUserAsksReceiveWithoutOrderNo() {
        ShoppingAssistantService service = new ShoppingAssistantService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools);

        String answer = service.handleOrderAction(1L, "确认收货");

        assertTrue(answer.contains("订单号"));
        verify(orderTools, never()).receiveOrderDetailed(eq(1L), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void handleOrderAction_shouldApplyAfterSale_whenUserAsksReturnWithOrderNo() {
        ShoppingAssistantService service = new ShoppingAssistantService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools);
        when(orderTools.applyAfterSaleDetailed(1L, "ORDER123", "RETURN_REFUND", "不想要了")).thenReturn(ApiResponse.ok(Map.of("ok", true)));

        String answer = service.handleOrderAction(1L, "申请退货 订单 ORDER123 原因：不想要了");

        assertTrue(answer.contains("退货"));
        assertTrue(answer.contains("ORDER123"));
        verify(orderTools).applyAfterSaleDetailed(1L, "ORDER123", "RETURN_REFUND", "不想要了");
    }

    @Test
    void handleOrderAction_shouldApplyOnlyRefund_whenUserAsksRefundWithOrderNo() {
        ShoppingAssistantService service = new ShoppingAssistantService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools);
        when(orderTools.applyAfterSaleDetailed(1L, "ORDER123", "ONLY_REFUND", "商品降价了")).thenReturn(ApiResponse.ok(Map.of("ok", true)));

        String answer = service.handleOrderAction(1L, "申请退款 订单 ORDER123 原因：商品降价了");

        assertTrue(answer.contains("仅退款"));
        assertTrue(answer.contains("ORDER123"));
        verify(orderTools).applyAfterSaleDetailed(1L, "ORDER123", "ONLY_REFUND", "商品降价了");
    }

    @Test
    void handleOrderAction_shouldAskForOrderNo_whenUserAsksAfterSaleWithoutOrderNo() {
        ShoppingAssistantService service = new ShoppingAssistantService(chatClientBuilder, vectorStore, ragService, promptService, productTools, cartTools, orderTools);

        String answer = service.handleOrderAction(1L, "申请退款");

        assertTrue(answer.contains("订单号"));
        verify(orderTools, never()).applyAfterSaleDetailed(eq(1L), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}
