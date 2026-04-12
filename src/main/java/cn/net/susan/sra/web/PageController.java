package cn.net.susan.sra.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.ui.Model;

/**
 * 页面路由控制器
 * 提供站点各页面的视图路由与必要的模型数据注入
 */
@Controller
public class PageController {

    private final String gatewayBaseUrl;

    /**
     * 构造方法
     *
     * @param gatewayBaseUrl 网关基础地址（由配置提供，直接透传给前端）
     */
    public PageController(@Value("${sra.gateway.base-url:}") String gatewayBaseUrl) {
        this.gatewayBaseUrl = gatewayBaseUrl;
    }

    /**
     * 主页
     *
     * @param model 视图模型
     * @return 视图名称
     */
    @GetMapping("/")
    public String home(Model model) {
        addGatewayBaseUrl(model);
        return "home";
    }

    @GetMapping("/favicon.ico")
    @ResponseBody
    public ResponseEntity<Void> favicon() {
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    /**
     * 对话页
     *
     * @param model 视图模型
     * @return 视图名称
     */
    @GetMapping("/chat")
    public String chat(Model model) {
        addGatewayBaseUrl(model);
        return "chat";
    }

    /**
     * 订单页
     *
     * @param model 视图模型
     * @return 视图名称
     */
    @GetMapping("/orders")
    public String orders(Model model) {
        addGatewayBaseUrl(model);
        return "orders";
    }

    /**
     * 执行 orderDetail
     *
     * @param model 参数
     * @return 返回值
     */
    @GetMapping("/orders/detail")
    public String orderDetail(Model model) {
        addGatewayBaseUrl(model);
        return "order-detail";
    }

    /**
     * 购物车页
     *
     * @param model 视图模型
     * @return 视图名称
     */
    @GetMapping("/cart")
    public String cart(Model model) {
        addGatewayBaseUrl(model);
        return "cart";
    }

    /**
     * 支付页
     *
     * @param model 视图模型
     * @return 视图名称
     */
    @GetMapping("/pay")
    public String pay(Model model) {
        addGatewayBaseUrl(model);
        return "pay";
    }

    /**
     * 收藏页
     *
     * @param model 视图模型
     * @return 视图名称
     */
    @GetMapping("/favorites")
    public String favorites(Model model) {
        addGatewayBaseUrl(model);
        return "favorites";
    }

    /**
     * 推荐页
     *
     * @param model 视图模型
     * @return 视图名称
     */
    @GetMapping("/recommendations")
    public String recommendations(Model model) {
        addGatewayBaseUrl(model);
        return "recommendations";
    }

    /**
     * 登录页
     *
     * @param model 视图模型
     * @return 视图名称
     */
    @GetMapping("/login")
    public String login(Model model) {
        addGatewayBaseUrl(model);
        return "login";
    }

    private void addGatewayBaseUrl(Model model) {
        model.addAttribute("gatewayBaseUrl", gatewayBaseUrl);
    }
}
