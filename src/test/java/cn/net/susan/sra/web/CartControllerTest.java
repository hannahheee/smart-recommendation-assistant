package cn.net.susan.sra.web;

import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.exception.BusinessException;
import cn.net.susan.sra.domain.CartAddRequest;
import cn.net.susan.sra.domain.CartAddResponse;
import cn.net.susan.sra.user.UserContext;
import cn.net.susan.sra.service.CartSelectionService;
import cn.net.susan.sra.service.CartService;
import cn.net.susan.sra.user.UserContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = CartController.class)
/**
 * Web 控制器：CartControllerTest
 */
class CartControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CartService cartService;

    @MockBean
    private CartSelectionService cartSelectionService;

    @BeforeEach
    void setUp() {
        UserContextHolder.set(UserContext.builder().userId(1L).build());
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void addToCart_shouldReturnOk_whenAddSuccess() throws Exception {
        CartAddResponse resp = new CartAddResponse();
        resp.setAdded(true);
        resp.setCartQuantityTotal(3);
        Mockito.when(cartService.addToCart(Mockito.any(CartAddRequest.class))).thenReturn(resp);

        CartAddRequest request = new CartAddRequest();
        request.setUserId("1");
        request.setProductId("P1001");
        request.setQuantity(1);

        mockMvc.perform(post("/api/cart/add")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.added").value(true))
                .andExpect(jsonPath("$.data.cartQuantityTotal").value(3));
    }

    @Test
    void deleteShoppingCart_shouldConvertStringIdsToLongList_whenRequestBodyIsStringArray() throws Exception {
        Mockito.when(cartService.deleteShoppingCart(Mockito.anyList())).thenReturn(2);

        mockMvc.perform(post("/api/cart/deleteShoppingCart")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[\"10\",\"11\"]"))
                .andExpect(status().isOk());

        Mockito.verify(cartService).deleteShoppingCart(Mockito.eq(List.of(10L, 11L)));
    }

    @Test
    void addToCart_shouldFail_whenProductIdInvalid() throws Exception {
        Mockito.when(cartService.addToCart(Mockito.argThat(req -> "abc".equals(req.getProductId()))))
                .thenThrow(new BusinessException(HttpStatus.OK, "INVALID_PRODUCT_ID", "无法解析商品ID"));

        CartAddRequest request = new CartAddRequest();
        request.setUserId("1");
        request.setProductId("abc");
        request.setQuantity(1);

        mockMvc.perform(post("/api/cart/add")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_ID"));
    }

    @Test
    void addToCart_shouldFail_whenAddFailed() throws Exception {
        Mockito.when(cartService.addToCart(Mockito.any(CartAddRequest.class)))
                .thenThrow(new BusinessException(HttpStatus.OK, "CART_ADD_FAILED", "加入购物车失败"));

        CartAddRequest request = new CartAddRequest();
        request.setUserId("1");
        request.setProductId("1001");
        request.setQuantity(1);

        mockMvc.perform(post("/api/cart/add")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CART_ADD_FAILED"));
    }

    @Test
    void queryCart_shouldReturnOk_whenSuccess() throws Exception {
        ShoppingCartProductDTO item = new ShoppingCartProductDTO();
        item.setId(1857355981847568400L);
        item.setProductId(9223372036854775807L);
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(item));
        ShoppingCartBuyDTO dto = new ShoppingCartBuyDTO();
        dto.setCouponGroupProductWebEntityList(List.of(group));
        Mockito.when(cartService.queryCart(1L)).thenReturn(dto);

        mockMvc.perform(get("/api/cart")
                        .header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.couponGroupProductWebEntityList[0].shoppingCartList[0].id").value("1857355981847568400"))
                .andExpect(jsonPath("$.data.couponGroupProductWebEntityList[0].shoppingCartList[0].productId").value("9223372036854775807"));
    }
}
