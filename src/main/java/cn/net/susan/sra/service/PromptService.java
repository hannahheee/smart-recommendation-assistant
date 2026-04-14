package cn.net.susan.sra.service;

import cn.net.susan.sra.domain.ChatRecommendedProduct;
import cn.net.susan.sra.domain.ChatSession;
import cn.net.susan.sra.user.UserContext;
import cn.net.susan.sra.user.UserContextHolder;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

@Service
public class PromptService {

    private final Environment environment;

    public PromptService(Environment environment) {
        this.environment = environment;
    }

    public String buildUserPrompt(Long userId, String message) {
        Long uid = userId != null ? userId : 0L;
        return "[userId:" + uid + "]\n" + (message == null ? "" : message);
    }

    public boolean shouldSkipRagAdvisorForToolFlow(String promptMessage) {
        if (promptMessage == null || promptMessage.isBlank()) {
            return false;
        }
        String s = promptMessage.replaceAll("\\s+", "");
        return s.contains("submitOrderFromSelectedCartItemsDetailed")
                || s.contains("submitOrderDetailed")
                || s.contains("queryMyOrdersDetailed")
                || s.contains("cancelOrderDetailed")
                || s.contains("receiveOrderDetailed")
                || s.contains("applyAfterSaleDetailed")
                || s.contains("checkOrderEligibleForReturnDetailed")
                || s.contains("submitReturnRequestDetailed")
                || s.contains("submitOrderReviewDetailed")
                || (s.contains("调用") && s.contains("submitOrder"));
    }

    public String buildToolAwarePrompt(String promptMessage) {
        String msg = promptMessage == null ? "" : promptMessage;
        if (!shouldSkipRagAdvisorForToolFlow(msg)) {
            return msg;
        }
        return """
                你是智能导购小马，一个面向电商场景的专业购物与订单助理。
                
                当前任务：用户明确要求你通过工具完成操作，请严格按以下规范执行。
                
                输出规范：
                1) 只输出与当前操作直接相关的结果，不做商品推荐、不扩展闲聊、不自作主张增加步骤。
                2) 工具返回为 ApiResponse：success=true 时输出简洁的成功结论；success=false 时仅输出 message，不编造订单号/地址/金额等任何数据。
                3) 用户已确认的场景（如“我确认下单”）禁止再次询问确认，直接调用工具完成动作。
                
                工具调用规范：
                1) 当用户消息中明确出现工具名（例如 submitOrderFromSelectedCartItemsDetailed / submitOrderDetailed / queryMyOrdersDetailed）或明确要求“调用某工具”时，必须优先调用对应工具完成动作。
                2) 如信息不足导致无法调用工具，仅提出最少必要的澄清问题（一次问清关键字段），不要给出不确定的结论。
                
                用户消息：
                """ + msg;
    }

    public String buildSystemPrompt(String scene, Long userId, ChatSession session) {
        String s = scene != null ? scene.trim().toLowerCase() : "";
        if (s.isBlank()) {
            s = "default";
        }
        String base = environment.getProperty("sra.ai.prompt.system." + s);
        if (base == null || base.isBlank()) {
            base = environment.getProperty("sra.ai.prompt.system.default");
        }
        if (base == null || base.isBlank()) {
            base = "你是智能导购小马，一个面向电商场景的专业导购与订单助理。";
        }

        StringBuilder sb = new StringBuilder();
        sb.append(base);

        Long uid = userId != null ? userId : 0L;
        UserContext ctx = UserContextHolder.get();
        String nickname = ctx != null && ctx.getNickname() != null ? ctx.getNickname().trim() : "";
        sb.append("\n\n用户画像：");
        sb.append("\n- userId: ").append(uid);
        if (!nickname.isBlank()) {
            sb.append("\n- nickname: ").append(nickname);
        }

        Integer budgetMin = session != null ? session.getBudgetMinYuan() : null;
        Integer budgetMax = session != null ? session.getBudgetMaxYuan() : null;
        if (budgetMin != null || budgetMax != null) {
            sb.append("\n\n预算偏好：");
            if (budgetMin != null && budgetMax != null) {
                sb.append(budgetMin).append("-").append(budgetMax).append(" 元");
            } else if (budgetMax != null) {
                sb.append("不超过 ").append(budgetMax).append(" 元");
            } else {
                sb.append("不少于 ").append(budgetMin).append(" 元");
            }
        }

        List<ChatRecommendedProduct> last = session != null ? session.getLastRecommendedProducts() : null;
        if (last != null && !last.isEmpty()) {
            sb.append("\n\n当前上下文：");
            sb.append("\n- 最近一次推荐商品（用于“第一个/第二个商品”等指代）：");
            for (int i = 0; i < last.size(); i++) {
                ChatRecommendedProduct p = last.get(i);
                if (p == null) {
                    continue;
                }
                String title = p.getTitle() != null ? p.getTitle().trim() : "";
                String pid = p.getProductId() != null ? p.getProductId().trim() : "";
                if (title.isBlank() && pid.isBlank()) {
                    continue;
                }
                sb.append("\n  ").append(i + 1).append(") ");
                sb.append(title.isBlank() ? "商品" : title);
                if (!pid.isBlank()) {
                    sb.append(" (productId=").append(pid).append(")");
                }
            }
        }
        return sb.toString();
    }
}
