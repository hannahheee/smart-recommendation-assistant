package cn.net.susan.sra.tool;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.service.CartService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/**
 * 工具函数：CartToolsTest
 */
class CartToolsTest {

    @Mock
    private CartService cartService;

    @Test
    void addShoppingCartDetailed_shouldReturnInvalidProductId_whenNoDigits() {
        CartTools cartTools = new CartTools(cartService);

        ApiResponse<Long> result = cartTools.addShoppingCartDetailed(1L, "华硕笔记本 华硕", 1);

        assertFalse(result.isSuccess());
        assertEquals("INVALID_PRODUCT_ID", result.getCode());
        verifyNoInteractions(cartService);
    }

    @Test
    void addShoppingCartDetailed_shouldCallCartService_whenProductIdHasDigits() {
        when(cartService.addToCartDetailed(1L, 1001L, 1)).thenReturn(ApiResponse.ok(true));
        CartTools cartTools = new CartTools(cartService);

        ApiResponse<Long> result = cartTools.addShoppingCartDetailed(1L, "productId=1001", null);

        assertTrue(result.isSuccess());
        assertEquals("OK", result.getCode());
        assertEquals(1001L, result.getData());
        verify(cartService).addToCartDetailed(1L, 1001L, 1);
    }
}
