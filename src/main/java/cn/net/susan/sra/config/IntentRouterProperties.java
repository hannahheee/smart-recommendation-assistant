package cn.net.susan.sra.config;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "sra.ai.router")
public class IntentRouterProperties {

    private boolean enabled = true;

    private double lowConfidenceThreshold = 0.33;

    private double ambiguousMargin = 0.05;

    private int maxMessageChars = 500;

    private RoutePrototypes routePrototypes = new RoutePrototypes();

    private WorkflowPrototypes workflowPrototypes = new WorkflowPrototypes();

    @Data
    public static class RoutePrototypes {
        private List<String> workflow = new ArrayList<>(List.of(
                "我要下单",
                "帮我结算购物车",
                "提交订单",
                "我要退货退款",
                "申请售后",
                "我要评价这个订单",
                "把订单地址改一下"
        ));

        private List<String> tool = new ArrayList<>(List.of(
                "查看购物车",
                "把商品加入购物车",
                "删除购物车商品",
                "查询订单",
                "取消订单",
                "确认收货"
        ));

        private List<String> recommendation = new ArrayList<>(List.of(
                "推荐一款性价比高的耳机",
                "帮我推荐适合通勤的降噪耳机",
                "预算 500 元以内推荐机械键盘",
                "想买显示器，有什么推荐"
        ));

        private List<String> chat = new ArrayList<>(List.of(
                "你好",
                "你是谁",
                "你能做什么",
                "给我讲讲怎么选耳机"
        ));
    }

    @Data
    public static class WorkflowPrototypes {
        private List<String> orderCheckout = new ArrayList<>(List.of(
                "我要下单",
                "帮我结算购物车",
                "提交订单",
                "买购物车第一个"
        ));

        private List<String> afterSale = new ArrayList<>(List.of(
                "我要退货",
                "我要退款",
                "申请售后",
                "这个订单质量问题想退"
        ));

        private List<String> review = new ArrayList<>(List.of(
                "我要评价",
                "给订单打五星",
                "发布好评",
                "匿名评价一下"
        ));

        private List<String> addressChange = new ArrayList<>(List.of(
                "改地址",
                "修改收货地址",
                "把订单地址改成",
                "收货信息写错了"
        ));
    }
}
