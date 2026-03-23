package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallOrderClient;
import cn.net.susan.sra.domain.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private MallOrderClient mallOrderClient;

    @Test
    void submitOrder_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<String> resp = service.submitOrder(null, List.of("10"));

        assertFalse(resp.isSuccess());
        assertEquals("INVALID_USER_ID", resp.getCode());
    }

    @Test
    void submitOrder_shouldReturnOrderNo_whenClientReturnsWrappedData() {
        when(mallOrderClient.confirm(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of(
                        "orderSubmitDTO", Map.of(
                                "items", List.of(Map.of("shoppingCartId", 10L), Map.of("shoppingCartId", 11L)),
                                "couponIds", List.of()
                        )
                )
        ));
        when(mallOrderClient.submit(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("orderNo", "ORDER123")
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<String> resp = service.submitOrder(1L, List.of("10", "11"));

        assertTrue(resp.isSuccess());
        assertEquals("ORDER123", resp.getData());

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(mallOrderClient).submit(captor.capture());
        Object body = captor.getValue();
        assertTrue(body instanceof Map);
        Map<?, ?> map = (Map<?, ?>) body;
        assertEquals(List.of(
                buildSettlementItem(10L, null),
                buildSettlementItem(11L, null)
        ), map.get("items"));
    }

    @Test
    void submitOrder_shouldConvertConfirmDataToSubmitDto_whenConfirmReturnsFullConfirmPayload() {
        when(mallOrderClient.confirm(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of(
                        "tradeCode", "T1",
                        "defaultAddress", Map.of("id", "2013221260809838592"),
                        "items", List.of(Map.of("id", "2032755250619518976"))
                )
        ));
        when(mallOrderClient.submit(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("orderNo", "ORDER123")
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<String> resp = service.submitOrder(1L, List.of("2032755250619518976"));

        assertTrue(resp.isSuccess());

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(mallOrderClient).submit(captor.capture());
        Object body = captor.getValue();
        assertTrue(body instanceof Map);
        Map<?, ?> map = (Map<?, ?>) body;
        assertEquals("T1", map.get("tradeCode"));
        assertEquals(2013221260809838592L, map.get("deliveryAddressId"));
        assertEquals(List.of(buildSettlementItem(2032755250619518976L, null)), map.get("items"));
    }

    @Test
    void submitOrder_shouldFail_whenCartSelectionEmpty() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<String> resp = service.submitOrder(1L, List.of());

        assertFalse(resp.isSuccess());
        assertEquals("EMPTY_CART_SELECTION", resp.getCode());
    }

    @Test
    void confirmOrder_shouldReturnSuccess_whenClientReturnsWrappedData() {
        when(mallOrderClient.confirm(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("ok", true)
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.confirmOrder(1L, List.of("10"));

        assertTrue(resp.isSuccess());
    }

    @Test
    void confirmOrderByPayload_shouldReturnSuccess_whenClientReturnsWrappedData() {
        when(mallOrderClient.confirm(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("ok", true)
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.confirmOrderByPayload(Map.of(
                "items", List.of(Map.of("shoppingCartId", 10L)),
                "couponIds", List.of()
        ));

        assertTrue(resp.isSuccess());
    }

    @Test
    void submitOrder_shouldFailWithFriendlyMessage_whenClientReturnsCode500() {
        when(mallOrderClient.confirm(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of(
                        "orderSubmitDTO", Map.of(
                                "items", List.of(Map.of("shoppingCartId", 10L)),
                                "couponIds", List.of()
                        )
                )
        ));
        when(mallOrderClient.submit(any())).thenReturn(Map.of(
                "code", 500,
                "message", "internal error"
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<String> resp = service.submitOrder(1L, List.of("10"));

        assertFalse(resp.isSuccess());
        assertEquals("ORDER_SUBMIT_FAILED", resp.getCode());
        assertEquals("提交订单失败，请稍后重试", resp.getMessage());
    }

    private static Map<String, Object> buildSettlementItem(Long shoppingCartId, Long couponId) {
        LinkedHashMap<String, Object> item = new LinkedHashMap<>();
        item.put("shoppingCartId", shoppingCartId);
        item.put("couponId", couponId);
        return item;
    }

    @Test
    void queryOrders_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.queryOrders(null, 1, 10);

        assertFalse(resp.isSuccess());
        assertEquals("INVALID_USER_ID", resp.getCode());
    }

    @Test
    void queryOrders_shouldCallClientWithPageAndSize_whenValidArgs() {
        when(mallOrderClient.listOrders(anyInt(), anyInt())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("records", List.of(Map.of("id", "1")))
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.queryOrders(1L, 2, 30);

        assertTrue(resp.isSuccess());
        verify(mallOrderClient).listOrders(2, 30);
    }

    @Test
    void queryOrders_shouldClampPageAndSize_whenOutOfRange() {
        when(mallOrderClient.listOrders(anyInt(), anyInt())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("records", List.of())
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.queryOrders(1L, 0, 200);

        assertTrue(resp.isSuccess());
        verify(mallOrderClient).listOrders(1, 100);
    }

    @Test
    void cancelOrder_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.cancelOrder(null, "ORDER123");

        assertFalse(resp.isSuccess());
        assertEquals("INVALID_USER_ID", resp.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void cancelOrder_shouldFail_whenOrderCodeBlank() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.cancelOrder(1L, " ");

        assertFalse(resp.isSuccess());
        assertEquals("INVALID_ORDER_CODE", resp.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void cancelOrder_shouldCallCancel_whenClientReturnsWrappedSuccess() {
        when(mallOrderClient.cancel(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("ok", true)
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.cancelOrder(1L, "ORDER123");

        assertTrue(resp.isSuccess());
        verify(mallOrderClient).cancel(any());
    }

    @Test
    void cancelOrder_shouldFallbackToClose_whenCancelThrows() {
        when(mallOrderClient.cancel(any())).thenThrow(new RuntimeException("boom"));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.cancelOrder(1L, "ORDER123");

        assertFalse(resp.isSuccess());
        assertEquals("ORDER_CANCEL_FAILED", resp.getCode());
        verify(mallOrderClient).cancel(argThat(body -> body instanceof Map<?, ?> m && "ORDER123".equals(m.get("tradeCode"))));
        verify(mallOrderClient, never()).close(any());
    }

    @Test
    void receiveOrder_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.receiveOrder(null, "ORDER123");

        assertFalse(resp.isSuccess());
        assertEquals("INVALID_USER_ID", resp.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void receiveOrder_shouldFail_whenOrderCodeBlank() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.receiveOrder(1L, " ");

        assertFalse(resp.isSuccess());
        assertEquals("INVALID_ORDER_CODE", resp.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void receiveOrder_shouldCallReceive_whenClientReturnsWrappedSuccess() {
        when(mallOrderClient.receive(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("ok", true)
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.receiveOrder(1L, "ORDER123");

        assertTrue(resp.isSuccess());
        verify(mallOrderClient).receive(any());
    }

    @Test
    void receiveOrder_shouldFallbackToConfirmReceive_whenReceiveThrows() {
        when(mallOrderClient.receive(any())).thenThrow(new RuntimeException("boom"));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.receiveOrder(1L, "ORDER123");

        assertFalse(resp.isSuccess());
        assertEquals("ORDER_RECEIVE_FAILED", resp.getCode());
        verify(mallOrderClient).receive(argThat(body -> body instanceof Map<?, ?> m && "ORDER123".equals(m.get("tradeCode"))));
        verify(mallOrderClient, never()).confirmReceive(any());
    }

    @Test
    void applyAfterSale_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.applyAfterSale(null, "ORDER123", "不想要了");

        assertFalse(resp.isSuccess());
        assertEquals("INVALID_USER_ID", resp.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void applyAfterSale_shouldReturnOk_whenReasonBlank() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.applyAfterSale(1L, "ORDER123", " ");

        assertTrue(resp.isSuccess());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void markOrderPaid_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.markOrderPaid(null, "ORDER123", "alipay");

        assertFalse(resp.isSuccess());
        assertEquals("INVALID_USER_ID", resp.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void markOrderPaid_shouldReturnOk_whenValidArgs() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.markOrderPaid(1L, "ORDER123", "wechat");

        assertTrue(resp.isSuccess());
        verifyNoInteractions(mallOrderClient);
    }
}
