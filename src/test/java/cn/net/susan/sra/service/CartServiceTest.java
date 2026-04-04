package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallShoppingCartClient;
import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.exception.BusinessException;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/**
 * 业务服务：CartServiceTest
 */
class CartServiceTest {

    @Mock
    private MallShoppingCartClient mallShoppingCartClient;

    @Test
    void addToCart_shouldReturnTrue_whenClientReturnsTrue() {
        when(mallShoppingCartClient.addShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        boolean ok = cartService.addToCart(1L, 1001L, 2);

        assertTrue(ok);

        ArgumentCaptor<ShoppingCartDTO> captor = ArgumentCaptor.forClass(ShoppingCartDTO.class);
        org.mockito.Mockito.verify(mallShoppingCartClient).addShoppingCart(captor.capture());
        ShoppingCartDTO sent = captor.getValue();
        assertEquals(1L, sent.getUserId());
        assertEquals(1001L, sent.getProductId());
        assertEquals(2, sent.getQuantity());
    }

    @Test
    void addToCart_shouldReturnTrue_whenClientReturnsNull() {
        when(mallShoppingCartClient.addShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(null);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        boolean ok = cartService.addToCart(1L, 1001L, 1);

        assertTrue(ok);
    }

    @Test
    void addToCartDetailed_shouldReturnSuccess_whenClientReturnsFalse() {
        when(mallShoppingCartClient.addShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(false);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        ApiResponse<Boolean> resp = cartService.addToCartDetailed(1L, 1001L, 1);

        assertTrue(resp.isSuccess());
    }

    @Test
    void addToCart_shouldUnwrapBoolean_whenClientReturnsWrappedData() {
        when(mallShoppingCartClient.addShoppingCart(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Map.of("success", true, "data", true));
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        boolean ok = cartService.addToCart(1L, 1001L, 1);

        assertTrue(ok);
    }

    @Test
    void addToCartDetailed_shouldReturnFailCode_whenClientReturnsFailureWrapper() {
        when(mallShoppingCartClient.addShoppingCart(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Map.of("success", false, "code", "OUT_OF_STOCK", "message", "库存不足", "data", false));
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        ApiResponse<Boolean> resp = cartService.addToCartDetailed(1L, 1001L, 1);

        assertFalse(resp.isSuccess());
        assertEquals("OUT_OF_STOCK", resp.getCode());
        assertEquals("库存不足", resp.getMessage());
    }

    @Test
    void updateCartItemQuantityDetailed_shouldReturnSuccess_whenClientReturnsTrue() {
        when(mallShoppingCartClient.updateShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        ApiResponse<Boolean> resp = cartService.updateCartItemQuantityDetailed(1L, 10L, 3);

        assertTrue(resp.isSuccess());
        ArgumentCaptor<ShoppingCartDTO> captor = ArgumentCaptor.forClass(ShoppingCartDTO.class);
        verify(mallShoppingCartClient).updateShoppingCart(captor.capture());
        ShoppingCartDTO sent = captor.getValue();
        assertEquals(10L, sent.getId());
        assertEquals(1L, sent.getUserId());
        assertEquals(3, sent.getQuantity());
    }

    @Test
    void updateCartItemQuantityDetailed_shouldReturnSuccess_whenClientReturnsNull() {
        when(mallShoppingCartClient.updateShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(null);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        ApiResponse<Boolean> resp = cartService.updateCartItemQuantityDetailed(1L, 10L, 3);

        assertTrue(resp.isSuccess());
    }

    @Test
    void updateCartItemQuantityDetailed_shouldAttachProductId_whenCartContainsItem() {
        ShoppingCartProductDTO item = new ShoppingCartProductDTO();
        item.setId(10L);
        item.setProductId(1001L);
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(item));
        ShoppingCartBuyDTO cart = new ShoppingCartBuyDTO();
        cart.setCouponGroupProductWebEntityList(List.of(group));

        when(mallShoppingCartClient.getShoppingCartProduct(org.mockito.ArgumentMatchers.any())).thenReturn(cart);
        when(mallShoppingCartClient.updateShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        ApiResponse<Boolean> resp = cartService.updateCartItemQuantityDetailed(1L, 10L, 2);

        assertTrue(resp.isSuccess());
        ArgumentCaptor<ShoppingCartDTO> captor = ArgumentCaptor.forClass(ShoppingCartDTO.class);
        verify(mallShoppingCartClient).updateShoppingCart(captor.capture());
        assertEquals(1001L, captor.getValue().getProductId());
    }

    @Test
    void deleteCartItemDetailed_shouldReturnSuccess_whenClientReturnsTrue() {
        when(mallShoppingCartClient.deleteShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        ApiResponse<Boolean> resp = cartService.deleteCartItemDetailed(1L, 10L);

        assertTrue(resp.isSuccess());
        ArgumentCaptor<List> captor = ArgumentCaptor.forClass(List.class);
        verify(mallShoppingCartClient).deleteShoppingCart(captor.capture());
        List<?> sent = captor.getValue();
        assertEquals(List.of(10L), sent);
    }

    @Test
    void deleteCartItemDetailed_shouldReturnSuccess_whenClientReturnsNull() {
        when(mallShoppingCartClient.deleteShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(null);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        ApiResponse<Boolean> resp = cartService.deleteCartItemDetailed(1L, 10L);

        assertTrue(resp.isSuccess());
    }

    @Test
    void deleteShoppingCart_shouldReturnRows_whenClientReturnsNumber() {
        when(mallShoppingCartClient.deleteShoppingCart(org.mockito.ArgumentMatchers.any())).thenReturn(2);
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        int rows = cartService.deleteShoppingCart(List.of(10L, 11L));

        assertEquals(2, rows);
    }

    @Test
    void deleteShoppingCart_shouldThrowBusinessException_whenClientReturnsFailureWrapper() {
        when(mallShoppingCartClient.deleteShoppingCart(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Map.of("success", false, "code", "CART_DELETE_FAILED", "message", "删除失败"));
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        BusinessException ex = assertThrows(BusinessException.class, () -> cartService.deleteShoppingCart(List.of(10L)));

        assertEquals("CART_DELETE_FAILED", ex.getCode());
        assertEquals("删除失败", ex.getMessage());
    }

    @Test
    void countTotalQuantity_shouldReturnZero_whenCartNull() {
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());
        assertEquals(0, cartService.countTotalQuantity(null));
    }

    @Test
    void countTotalQuantity_shouldSumQuantities_whenCartHasItems() {
        CartService cartService = new CartService(mallShoppingCartClient, new ObjectMapper());

        ShoppingCartProductDTO item1 = new ShoppingCartProductDTO();
        item1.setQuantity(2);
        ShoppingCartProductDTO item2 = new ShoppingCartProductDTO();
        item2.setQuantity(null);
        ShoppingCartProductDTO item3 = new ShoppingCartProductDTO();
        item3.setQuantity(-1);

        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(item1, item2, item3));

        ShoppingCartBuyDTO cart = new ShoppingCartBuyDTO();
        cart.setCouponGroupProductWebEntityList(List.of(group));

        assertEquals(2, cartService.countTotalQuantity(cart));
    }
}
