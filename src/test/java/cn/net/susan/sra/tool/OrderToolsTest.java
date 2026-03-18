package cn.net.susan.sra.tool;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.service.CartSelectionService;
import cn.net.susan.sra.service.OrderService;
import java.util.List;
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
}

