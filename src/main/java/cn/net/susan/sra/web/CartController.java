package cn.net.susan.sra.web;

import cn.net.susan.sra.client.dto.ShoppingCartBuyDTO;
import cn.net.susan.sra.domain.CartAddRequest;
import cn.net.susan.sra.domain.CartAddResponse;
import cn.net.susan.sra.domain.CartDeleteItemRequest;
import cn.net.susan.sra.domain.CartSelectionRequest;
import cn.net.susan.sra.domain.CartUpdateQuantityRequest;
import cn.net.susan.sra.service.CartSelectionService;
import cn.net.susan.sra.service.CartService;
import cn.net.susan.sra.user.UserContextHolder;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 购物车接口
 * 提供加入购物车、查询购物车、更新数量与删除条目的REST接口
 */
@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;
    private final CartSelectionService cartSelectionService;

    /**
     * 构造方法
     *
     * @param cartService          购物车服务
     * @param cartSelectionService 购物车勾选服务
     */
    public CartController(CartService cartService, CartSelectionService cartSelectionService) {
        this.cartService = cartService;
        this.cartSelectionService = cartSelectionService;
    }

    /**
     * 加入购物车
     *
     * @param request 请求体，包含用户ID、商品ID与数量
     * @return 操作结果与购物车数量汇总
     */
    @PostMapping("/add")
    public CartAddResponse addToCart(@Valid @RequestBody CartAddRequest request) {
        request.setUserId(UserContextHolder.getUserIdString());
        return cartService.addToCart(request);
    }

    /**
     * 查询购物车
     *
     * @return 购物车详情
     */
    @GetMapping
    public ShoppingCartBuyDTO queryCart() {
        return cartService.queryCart(UserContextHolder.getUserId());
    }

    /**
     * 更新购物车条目数量
     *
     * @param request 请求体，包含用户ID、条目ID与目标数量
     * @return 操作结果与购物车数量汇总
     */
    @PostMapping("/updateQuantity")
    public CartAddResponse updateQuantity(@Valid @RequestBody CartUpdateQuantityRequest request) {
        request.setUserId(UserContextHolder.getUserIdString());
        return cartService.updateQuantity(request);
    }

    /**
     * 删除购物车条目
     *
     * @param request 请求体，包含用户ID与条目ID
     * @return 操作结果与购物车数量汇总
     */
    @PostMapping("/deleteItem")
    public CartAddResponse deleteItem(@Valid @RequestBody CartDeleteItemRequest request) {
        request.setUserId(UserContextHolder.getUserIdString());
        return cartService.deleteItem(request);
    }

    /**
     * 批量删除购物车条目
     * 上游接口要求传入购物车条目ID集合，不支持实体入参
     *
     * @param ids 购物车条目ID集合
     * @return 影响行数
     */
    @PostMapping("/deleteShoppingCart")
    public int deleteShoppingCart(@RequestBody @NotNull List<Long> ids) {
        return cartService.deleteShoppingCart(ids);
    }

    /**
     * 保存当前用户的购物车勾选状态
     *
     * userId 从当前请求上下文解析（Authorization/Cookie），不信任客户端透传的用户信息。
     *
     * @param request 勾选请求
     */
    @PostMapping("/selection")
    public void saveSelection(@Valid @RequestBody CartSelectionRequest request) {
        cartSelectionService.saveSelection(UserContextHolder.getUserId(), request.getCartItemIds());
    }

    /**
     * 获取当前用户已勾选的购物车条目ID集合
     *
     * userId 从当前请求上下文解析（Authorization/Cookie）。
     *
     * @return 购物车条目ID集合
     */
    @GetMapping("/selection")
    public List<String> getSelection() {
        return cartSelectionService.getSelection(UserContextHolder.getUserId());
    }
}
