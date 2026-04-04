package cn.net.susan.sra.tool;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.service.CartSelectionService;
import cn.net.susan.sra.service.OrderService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/**
 * 工具函数：OrderToolsTest
 */
class OrderToolsTest {

    @Mock
    private OrderService orderService;

    @Test
    void submitOrderFromSelectedCartItemsDetailed_shouldFail_whenNoSelection() {
        CartSelectionService cartSelectionService = new CartSelectionService();
        OrderTools orderTools = new OrderTools(orderService, cartSelectionService);

        ApiResponse<String> resp = orderTools.submitOrderFromSelectedCartItemsDetailed(1L);

        assertFalse(resp.isSuccess());
        assertEquals("EMPTY_CART_SELECTION", resp.getCode());
    }

    @Test
    void submitOrderFromSelectedCartItemsDetailed_shouldClearSelection_whenSubmitSuccess() {
        CartSelectionService cartSelectionService = new CartSelectionService();
        cartSelectionService.saveSelection(1L, List.of("10", "11"));
        OrderTools orderTools = new OrderTools(orderService, cartSelectionService);
        when(orderService.submitOrder(eq(1L), any())).thenReturn(ApiResponse.ok("ORDER_NO"));

        ApiResponse<String> resp = orderTools.submitOrderFromSelectedCartItemsDetailed(1L);

        assertTrue(resp.isSuccess());
        assertTrue(cartSelectionService.getSelection(1L).isEmpty());
        verify(orderService).submitOrder(eq(1L), eq(List.of("10", "11")));
    }

    @Test
    void cancelOrderDetailed_shouldDelegateToService() {
        CartSelectionService cartSelectionService = new CartSelectionService();
        OrderTools orderTools = new OrderTools(orderService, cartSelectionService);
        when(orderService.cancelOrder(1L, "ORDER123")).thenReturn(ApiResponse.ok(Map.of("ok", true)));

        ApiResponse<Object> resp = orderTools.cancelOrderDetailed(1L, "ORDER123");

        assertTrue(resp.isSuccess());
        verify(orderService).cancelOrder(1L, "ORDER123");
    }

    @Test
    void receiveOrderDetailed_shouldDelegateToService() {
        CartSelectionService cartSelectionService = new CartSelectionService();
        OrderTools orderTools = new OrderTools(orderService, cartSelectionService);
        when(orderService.receiveOrder(1L, "ORDER123")).thenReturn(ApiResponse.ok(Map.of("ok", true)));

        ApiResponse<Object> resp = orderTools.receiveOrderDetailed(1L, "ORDER123");

        assertTrue(resp.isSuccess());
        verify(orderService).receiveOrder(1L, "ORDER123");
    }

    @Test
    void applyAfterSaleDetailed_shouldDelegateToService() {
        CartSelectionService cartSelectionService = new CartSelectionService();
        OrderTools orderTools = new OrderTools(orderService, cartSelectionService);
        when(orderService.applyAfterSale(1L, "ORDER123", "不想要了", "RETURN_REFUND")).thenReturn(ApiResponse.ok(Map.of("ok", true)));

        ApiResponse<Object> resp = orderTools.applyAfterSaleDetailed(1L, "ORDER123", "RETURN_REFUND", "不想要了");

        assertTrue(resp.isSuccess());
        verify(orderService).applyAfterSale(1L, "ORDER123", "不想要了", "RETURN_REFUND");
    }

    @Test
    void checkOrderEligibleForReturnDetailed_shouldReturnTrue_whenQualityIssue() {
        CartSelectionService cartSelectionService = new CartSelectionService();
        OrderTools orderTools = new OrderTools(orderService, cartSelectionService);

        ApiResponse<Object> resp = orderTools.checkOrderEligibleForReturnDetailed(1L, "ORDER123", "QUALITY_ISSUE");

        assertTrue(resp.isSuccess());
        assertEquals(Boolean.TRUE, resp.getData());
    }

    @Test
    void checkOrderEligibleForReturnDetailed_shouldReturnFalse_whenNotQualityIssue() {
        CartSelectionService cartSelectionService = new CartSelectionService();
        OrderTools orderTools = new OrderTools(orderService, cartSelectionService);

        ApiResponse<Object> resp = orderTools.checkOrderEligibleForReturnDetailed(1L, "ORDER123", "USER_REASON");

        assertTrue(resp.isSuccess());
        assertEquals(Boolean.FALSE, resp.getData());
    }

    @Test
    void submitReturnRequestDetailed_shouldDelegateToService_whenQualityIssue() {
        CartSelectionService cartSelectionService = new CartSelectionService();
        OrderTools orderTools = new OrderTools(orderService, cartSelectionService);
        when(orderService.applyAfterSale(1L, "ORDER123", "杂音", "RETURN_REFUND")).thenReturn(ApiResponse.ok(Map.of("ok", true)));

        ApiResponse<Object> resp = orderTools.submitReturnRequestDetailed(1L, "ORDER123", "QUALITY_ISSUE", "杂音");

        assertTrue(resp.isSuccess());
        verify(orderService).applyAfterSale(1L, "ORDER123", "杂音", "RETURN_REFUND");
    }
}
