package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallOrderClient;
import cn.net.susan.sra.client.dto.OrderEvaluateProductItemDTO;
import cn.net.susan.sra.client.dto.MallOrderConfirmDTO;
import cn.net.susan.sra.client.dto.MallOrderSubmitDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/**
 * 业务服务：OrderServiceTest
 */
class OrderServiceTest {

    @Mock
    private MallOrderClient mallOrderClient;

    @Test
    void submitOrder_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.submitOrder(null, List.of("10")));
        assertEquals("INVALID_USER_ID", ex.getCode());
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
        ObjectMapper objectMapper = new ObjectMapper();
        OrderService service = new OrderService(mallOrderClient, objectMapper);

        ApiResponse<String> resp = service.submitOrder(1L, List.of("10", "11"));

        assertTrue(resp.isSuccess());
        assertEquals("ORDER123", resp.getData());

        ArgumentCaptor<MallOrderConfirmDTO> confirmCaptor = ArgumentCaptor.forClass(MallOrderConfirmDTO.class);
        verify(mallOrderClient).confirm(confirmCaptor.capture());
        MallOrderConfirmDTO confirmBody = confirmCaptor.getValue();
        assertEquals(List.of(), confirmBody.getCouponIds());
        assertEquals(List.of(10L, 11L), confirmBody.getItems().stream().map(MallOrderConfirmDTO.Item::getShoppingCartId).toList());

        ArgumentCaptor<MallOrderSubmitDTO> captor = ArgumentCaptor.forClass(MallOrderSubmitDTO.class);
        verify(mallOrderClient).submit(captor.capture());
        MallOrderSubmitDTO body = captor.getValue();
        assertEquals(2, body.getItems().size());
        assertEquals(10L, body.getItems().get(0).getShoppingCartId());
        assertEquals(null, body.getItems().get(0).getCouponId());
        assertEquals(11L, body.getItems().get(1).getShoppingCartId());
        assertEquals(null, body.getItems().get(1).getCouponId());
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

        ArgumentCaptor<MallOrderSubmitDTO> captor = ArgumentCaptor.forClass(MallOrderSubmitDTO.class);
        verify(mallOrderClient).submit(captor.capture());
        MallOrderSubmitDTO body = captor.getValue();
        assertEquals("T1", body.getTradeCode());
        assertEquals(2013221260809838592L, body.getDeliveryAddressId());
        assertEquals(1, body.getItems().size());
        assertEquals(2032755250619518976L, body.getItems().get(0).getShoppingCartId());
        assertEquals(null, body.getItems().get(0).getCouponId());
    }

    @Test
    void submitOrder_shouldFail_whenCartSelectionEmpty() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.submitOrder(1L, List.of()));
        assertEquals("EMPTY_CART_SELECTION", ex.getCode());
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

        BusinessException ex = assertThrows(BusinessException.class, () -> service.submitOrder(1L, List.of("10")));
        assertEquals("ORDER_SUBMIT_FAILED", ex.getCode());
        assertEquals("提交订单失败，请稍后重试", ex.getMessage());
    }

    @Test
    void queryOrders_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.queryOrders(null, 1, 10));
        assertEquals("INVALID_USER_ID", ex.getCode());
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

        BusinessException ex = assertThrows(BusinessException.class, () -> service.cancelOrder(null, "ORDER123"));
        assertEquals("INVALID_USER_ID", ex.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void cancelOrder_shouldFail_whenOrderCodeBlank() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.cancelOrder(1L, " "));
        assertEquals("INVALID_ORDER_CODE", ex.getCode());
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
        verify(mallOrderClient).cancel(argThat(body -> body != null && "ORDER123".equals(body.getTradeCode())));
        verify(mallOrderClient, never()).close(any());
    }

    @Test
    void receiveOrder_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.receiveOrder(null, "ORDER123"));
        assertEquals("INVALID_USER_ID", ex.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void receiveOrder_shouldFail_whenOrderCodeBlank() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.receiveOrder(1L, " "));
        assertEquals("INVALID_ORDER_CODE", ex.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void receiveOrder_shouldCallConfirmReceive_whenClientReturnsWrappedSuccess() {
        when(mallOrderClient.confirmReceive(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("ok", true)
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.receiveOrder(1L, "ORDER123");

        assertTrue(resp.isSuccess());
        verify(mallOrderClient).confirmReceive(argThat(body -> body != null && "ORDER123".equals(body.getTradeCode())));
    }

    @Test
    void receiveOrder_shouldReturnFail_whenConfirmReceiveThrows() {
        when(mallOrderClient.confirmReceive(any())).thenThrow(new RuntimeException("boom"));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.receiveOrder(1L, "ORDER123");

        assertFalse(resp.isSuccess());
        verify(mallOrderClient).confirmReceive(argThat(body -> body != null && "ORDER123".equals(body.getTradeCode())));
    }

    @Test
    void applyAfterSale_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.applyAfterSale(null, "ORDER123", "不想要了"));
        assertEquals("INVALID_USER_ID", ex.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void applyAfterSale_shouldReturnOk_whenReasonBlank() {
        when(mallOrderClient.applyReturnByTrade(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("ok", true)
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.applyAfterSale(1L, "ORDER123", " ");

        assertTrue(resp.isSuccess());
        verify(mallOrderClient).applyReturnByTrade(argThat(body ->
                body != null
                        && "ORDER123".equals(body.getTradeCode())
                        && body.getRefundType() != null
                        && body.getRefundType() == 2
                        && body.getImages() != null
                        && body.getImages().isEmpty()
                        && String.valueOf(body.getContent()).contains("用户发起退货退款申请")
        ));
    }

    @Test
    void applyAfterSale_shouldCallOnlyRefundEndpoint_whenTypeIsOnlyRefund() {
        when(mallOrderClient.applyReturnByTrade(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("ok", true)
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.applyAfterSale(1L, "ORDER123", "", "ONLY_REFUND");

        assertTrue(resp.isSuccess());
        verify(mallOrderClient).applyReturnByTrade(argThat(body ->
                body != null
                        && "ORDER123".equals(body.getTradeCode())
                        && body.getRefundType() != null
                        && body.getRefundType() == 1
                        && String.valueOf(body.getContent()).contains("用户发起仅退款申请")
        ));
    }

    @Test
    void submitOrderReview_shouldFail_whenScoreOutOfRange() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () ->
                service.submitOrderReview(1L, "ORDER123", 6, "很好", false, List.of(), List.of())
        );
        assertEquals("INVALID_REVIEW_SCORE", ex.getCode());
        verifyNoInteractions(mallOrderClient);
    }

    @Test
    void submitOrderReview_shouldCallEvaluateEndpoint_whenValidArgs() {
        when(mallOrderClient.evaluate(any())).thenReturn(Map.of(
                "success", true,
                "data", Map.of("ok", true)
        ));
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        ApiResponse<Object> resp = service.submitOrderReview(
                1L,
                "ORDER123",
                5,
                "发货快，商品很好",
                true,
                List.of("http://img.example/review1.jpg"),
                List.of(buildReviewItem("1001", 5, "非常好", true))
        );

        assertTrue(resp.isSuccess());
        verify(mallOrderClient).evaluate(argThat(body ->
                body != null
                        && "ORDER123".equals(body.getTradeCode())
                        && body.getProductCommentList() != null
                        && body.getProductCommentList().size() == 1
                        && Integer.valueOf(5).equals(body.getProductCommentList().get(0).getRating())
                        && body.getItems() == null
        ));
    }

    private OrderEvaluateProductItemDTO buildReviewItem(String productId, Integer rating, String content, Boolean isAnonymous) {
        OrderEvaluateProductItemDTO item = new OrderEvaluateProductItemDTO();
        item.setProductId(productId);
        item.setRating(rating);
        item.setContent(content);
        item.setIsAnonymous(isAnonymous);
        item.setImages(List.of());
        return item;
    }

    @Test
    void markOrderPaid_shouldFail_whenUserIdNull() {
        OrderService service = new OrderService(mallOrderClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.markOrderPaid(null, "ORDER123", "alipay"));
        assertEquals("INVALID_USER_ID", ex.getCode());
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
