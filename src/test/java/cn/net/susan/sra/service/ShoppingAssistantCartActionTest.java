package cn.net.susan.sra.service;

import cn.net.susan.sra.client.dto.CouponGroupProductDTO;
import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.client.dto.ShoppingCartProductDTO;
import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.tool.CartTools;
import cn.net.susan.sra.tool.OrderTools;
import cn.net.susan.sra.tool.ProductTools;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
/**
 * 业务服务：ShoppingAssistantCartActionTest
 */
class ShoppingAssistantCartActionTest {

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

    @Mock
    private ChatSessionService chatSessionService;

    @Mock
    private ChatHistoryService chatHistoryService;

    @Mock
    private Environment environment;

    @Mock
    private ShoppingAgentService shoppingAgentService;

    @Test
    void handleCartAction_shouldAddFirstProduct_whenUserSaysFirst() {
        ShoppingAssistantService service = new ShoppingAssistantService(shoppingAgentService, productTools, cartTools, orderTools);

        ChatRecommendedProduct p1 = new ChatRecommendedProduct();
        p1.setProductId("1001");
        p1.setTitle("华硕笔记本 华硕");

        ShoppingCartProductDTO cartItem = new ShoppingCartProductDTO();
        cartItem.setProductName("华硕笔记本 华硕");
        cartItem.setQuantity(1);
        cartItem.setPayPrice(new BigDecimal("4999.00"));
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(cartItem));
        ShoppingCartBuyDTO cart = new ShoppingCartBuyDTO();
        cart.setCouponGroupProductWebEntityList(List.of(group));

        when(cartTools.addShoppingCartDetailed(1L, "1001", 1)).thenReturn(ApiResponse.ok(1001L));
        when(cartTools.queryShoppingCart(1L)).thenReturn(cart);

        String answer = service.handleCartAction(1L, "我想买第一个商品", List.of(p1));

        assertTrue(answer.contains("已为你加入购物车"));
        assertTrue(answer.contains("华硕笔记本"));
        assertTrue(answer.contains("当前购物车"));
        assertTrue(answer.contains("×1"));
        verify(cartTools).queryShoppingCart(1L);
    }

    @Test
    void handleCartAction_shouldReturnFailureReason_whenToolAddFailed() {
        ShoppingAssistantService service = new ShoppingAssistantService(shoppingAgentService, productTools, cartTools, orderTools);

        ChatRecommendedProduct p1 = new ChatRecommendedProduct();
        p1.setProductId("1001");
        p1.setTitle("华硕笔记本 华硕");

        when(cartTools.addShoppingCartDetailed(1L, "1001", 1))
                .thenReturn(ApiResponse.fail("CART_ADD_FAILED", "加入购物车失败（购物车服务返回失败）"));

        String answer = service.handleCartAction(1L, "我想买第一个商品", List.of(p1));

        assertFalse(answer.contains("CART_ADD_FAILED"));
        assertTrue(answer.contains("加入购物车失败（购物车服务返回失败）"));
        assertTrue(answer.contains("商品ID=1001"));
    }

    @Test
    void handleCartAction_shouldUpdateQuantity_whenUserSaysProductId() {
        ShoppingAssistantService service = new ShoppingAssistantService(shoppingAgentService, productTools, cartTools, orderTools);

        ShoppingCartProductDTO cartItem = new ShoppingCartProductDTO();
        cartItem.setId(10L);
        cartItem.setProductId(1001L);
        cartItem.setProductName("华硕笔记本 华硕");
        cartItem.setQuantity(1);
        cartItem.setPayPrice(new BigDecimal("4999.00"));
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(cartItem));
        ShoppingCartBuyDTO cartBefore = new ShoppingCartBuyDTO();
        cartBefore.setCouponGroupProductWebEntityList(List.of(group));

        ShoppingCartProductDTO cartItemAfter = new ShoppingCartProductDTO();
        cartItemAfter.setId(10L);
        cartItemAfter.setProductId(1001L);
        cartItemAfter.setProductName("华硕笔记本 华硕");
        cartItemAfter.setQuantity(2);
        cartItemAfter.setPayPrice(new BigDecimal("4999.00"));
        CouponGroupProductDTO groupAfter = new CouponGroupProductDTO();
        groupAfter.setShoppingCartList(List.of(cartItemAfter));
        ShoppingCartBuyDTO cartAfter = new ShoppingCartBuyDTO();
        cartAfter.setCouponGroupProductWebEntityList(List.of(groupAfter));

        when(cartTools.queryShoppingCart(1L)).thenReturn(cartBefore, cartAfter);
        when(cartTools.updateCartItemQuantityDetailed(1L, "10", 2)).thenReturn(ApiResponse.ok(true));

        String answer = service.handleCartAction(1L, "商品ID=1001 数量改为2", List.of());

        assertTrue(answer.contains("已为你修改购物车数量"));
        assertTrue(answer.contains("×2"));
        assertTrue(answer.contains("当前购物车"));
        verify(cartTools).updateCartItemQuantityDetailed(1L, "10", 2);
    }

    @Test
    void handleCartAction_shouldUpdateQuantity_whenUserSaysReduceTo() {
        ShoppingAssistantService service = new ShoppingAssistantService(shoppingAgentService, productTools, cartTools, orderTools);

        ShoppingCartProductDTO cartItem = new ShoppingCartProductDTO();
        cartItem.setId(10L);
        cartItem.setProductId(1001L);
        cartItem.setProductName("华硕笔记本 华硕");
        cartItem.setQuantity(5);
        cartItem.setPayPrice(new BigDecimal("4999.00"));
        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(cartItem));
        ShoppingCartBuyDTO cartBefore = new ShoppingCartBuyDTO();
        cartBefore.setCouponGroupProductWebEntityList(List.of(group));

        ShoppingCartProductDTO cartItemAfter = new ShoppingCartProductDTO();
        cartItemAfter.setId(10L);
        cartItemAfter.setProductId(1001L);
        cartItemAfter.setProductName("华硕笔记本 华硕");
        cartItemAfter.setQuantity(4);
        cartItemAfter.setPayPrice(new BigDecimal("4999.00"));
        CouponGroupProductDTO groupAfter = new CouponGroupProductDTO();
        groupAfter.setShoppingCartList(List.of(cartItemAfter));
        ShoppingCartBuyDTO cartAfter = new ShoppingCartBuyDTO();
        cartAfter.setCouponGroupProductWebEntityList(List.of(groupAfter));

        when(cartTools.queryShoppingCart(1L)).thenReturn(cartBefore, cartAfter);
        when(cartTools.updateCartItemQuantityDetailed(1L, "10", 4)).thenReturn(ApiResponse.ok(true));

        String answer = service.handleCartAction(1L, "把商品ID=1001 的数量减到4", List.of());

        assertTrue(answer.contains("已为你修改购物车数量"));
        assertTrue(answer.contains("×4"));
        assertTrue(answer.contains("5→4"));
        verify(cartTools).updateCartItemQuantityDetailed(1L, "10", 4);
    }

    @Test
    void handleCartAction_shouldDeleteSecondCartItem_whenUserSaysOrdinal() {
        ShoppingAssistantService service = new ShoppingAssistantService(shoppingAgentService, productTools, cartTools, orderTools);

        ShoppingCartProductDTO item1 = new ShoppingCartProductDTO();
        item1.setId(10L);
        item1.setProductId(1001L);
        item1.setProductName("华硕笔记本 华硕");
        item1.setQuantity(1);
        item1.setPayPrice(new BigDecimal("4999.00"));

        ShoppingCartProductDTO item2 = new ShoppingCartProductDTO();
        item2.setId(11L);
        item2.setProductId(2002L);
        item2.setProductName("无线鼠标");
        item2.setQuantity(1);
        item2.setPayPrice(new BigDecimal("99.00"));

        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(item1, item2));
        ShoppingCartBuyDTO cartBefore = new ShoppingCartBuyDTO();
        cartBefore.setCouponGroupProductWebEntityList(List.of(group));

        CouponGroupProductDTO groupAfter = new CouponGroupProductDTO();
        groupAfter.setShoppingCartList(List.of(item1));
        ShoppingCartBuyDTO cartAfter = new ShoppingCartBuyDTO();
        cartAfter.setCouponGroupProductWebEntityList(List.of(groupAfter));

        when(cartTools.queryShoppingCart(1L)).thenReturn(cartBefore, cartAfter);
        when(cartTools.deleteCartItemDetailed(1L, "11")).thenReturn(ApiResponse.ok(true));

        String answer = service.handleCartAction(1L, "购物车第2个 删除", List.of());

        assertTrue(answer.contains("已为你从购物车删除"));
        assertTrue(answer.contains("无线鼠标"));
        assertTrue(answer.contains("当前购物车"));
        verify(cartTools).deleteCartItemDetailed(1L, "11");
    }

    @Test
    void handleCartAction_shouldClearCart_whenUserSaysClearCart() {
        ShoppingAssistantService service = new ShoppingAssistantService(shoppingAgentService, productTools, cartTools, orderTools);

        ShoppingCartProductDTO item1 = new ShoppingCartProductDTO();
        item1.setId(10L);
        item1.setProductId(1001L);
        item1.setProductName("华硕笔记本 华硕");
        item1.setQuantity(1);
        item1.setPayPrice(new BigDecimal("4999.00"));

        ShoppingCartProductDTO item2 = new ShoppingCartProductDTO();
        item2.setId(11L);
        item2.setProductId(2002L);
        item2.setProductName("无线鼠标");
        item2.setQuantity(1);
        item2.setPayPrice(new BigDecimal("99.00"));

        CouponGroupProductDTO group = new CouponGroupProductDTO();
        group.setShoppingCartList(List.of(item1, item2));
        ShoppingCartBuyDTO cartBefore = new ShoppingCartBuyDTO();
        cartBefore.setCouponGroupProductWebEntityList(List.of(group));

        ShoppingCartBuyDTO cartAfter = new ShoppingCartBuyDTO();
        cartAfter.setCouponGroupProductWebEntityList(List.of());

        when(cartTools.queryShoppingCart(1L)).thenReturn(cartBefore, cartAfter);
        when(cartTools.deleteCartItemDetailed(1L, "10")).thenReturn(ApiResponse.ok(true));
        when(cartTools.deleteCartItemDetailed(1L, "11")).thenReturn(ApiResponse.ok(true));

        String answer = service.handleCartAction(1L, "清空购物车", List.of());

        assertTrue(answer.contains("已为你清空购物车"));
        assertTrue(answer.contains("当前购物车"));
        verify(cartTools).deleteCartItemDetailed(1L, "10");
        verify(cartTools).deleteCartItemDetailed(1L, "11");
    }

    @Test
    void handleCartAction_shouldAskUserToSpecify_whenCannotResolveProduct() {
        ShoppingAssistantService service = new ShoppingAssistantService(shoppingAgentService, productTools, cartTools, orderTools);

        String answer = service.handleCartAction(1L, "我想买第一个商品", List.of());

        assertTrue(answer.contains("未能识别"));
        assertTrue(answer.contains("商品ID"));
    }
}
