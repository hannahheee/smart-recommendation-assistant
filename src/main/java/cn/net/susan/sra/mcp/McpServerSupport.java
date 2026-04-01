package cn.net.susan.sra.mcp;

import cn.net.susan.sra.domain.ApiResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * MCP 服务端通用辅助方法集合。
 * <p>
 * 负责对工具名与入参进行规范化、构造统一失败响应、以及将强类型响应转换为 {@link ApiResponse}{@code <Object>}。
 */
public final class McpServerSupport {

    private McpServerSupport() {
    }

    /**
     * 规范化工具名。
     *
     * @param toolName 工具名
     * @return 去除首尾空白后的工具名；若入参为空则返回空串
     */
    public static String normalizeToolName(String toolName) {
        return toolName == null ? "" : toolName.trim();
    }

    /**
     * 规范化工具参数。
     *
     * @param arguments 原始参数
     * @return 非空参数 Map；当入参为空时返回空 Map
     */
    public static Map<String, Object> normalizeArguments(Map<String, Object> arguments) {
        return arguments == null ? Map.of() : arguments;
    }

    /**
     * 工具名缺失时的标准失败响应。
     *
     * @return 失败响应
     */
    public static ApiResponse<Object> missingToolName() {
        return ApiResponse.fail("MCP_TOOL_REQUIRED", "MCP 工具名不能为空");
    }

    /**
     * 工具未找到时的标准失败响应。
     *
     * @param toolName 工具名
     * @return 失败响应
     */
    public static ApiResponse<Object> toolNotFound(String toolName) {
        return ApiResponse.fail("MCP_TOOL_NOT_FOUND", "未找到 MCP 工具：" + toolName);
    }

    /**
     * 将强类型响应转换为 {@link ApiResponse}{@code <Object>}，用于统一向上游返回结构。
     *
     * @param response 原始响应
     * @return 转换后的响应；当入参为空时返回标准失败响应
     */
    public static ApiResponse<Object> toObject(ApiResponse<?> response) {
        ApiResponse<Object> result = new ApiResponse<>();
        if (response == null) {
            result.setSuccess(false);
            result.setCode("MCP_EMPTY_RESPONSE");
            result.setMessage("MCP 工具调用失败");
            result.setData(null);
            return result;
        }
        result.setSuccess(response.isSuccess());
        result.setCode(response.getCode());
        result.setMessage(response.getMessage());
        result.setData(response.getData());
        return result;
    }

    /**
     * 将值解析为 Long。
     *
     * @param value 原始值（Number 或可被解析的字符串）
     * @return 解析后的 Long；无法解析时返回 null
     */
    public static Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        String s = String.valueOf(value).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 将值解析为 Integer。
     *
     * @param value 原始值（Number 或可被解析的字符串）
     * @return 解析后的 Integer；无法解析时返回 null
     */
    public static Integer asInt(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        String s = String.valueOf(value).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 将值解析为非空字符串。
     *
     * @param value 原始值
     * @return 去除首尾空白后的字符串；为空或空白返回 null
     */
    public static String asString(Object value) {
        if (value == null) {
            return null;
        }
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }

    /**
     * 将值解析为字符串列表。
     * <p>
     * 支持入参为 {@link List} 或单个值；当入参为空或解析为空白时返回空列表。
     *
     * @param value 原始值
     * @return 字符串列表（非空）
     */
    public static List<String> asStringList(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            List<String> result = new ArrayList<>();
            for (Object item : list) {
                if (item == null) {
                    continue;
                }
                String s = String.valueOf(item).trim();
                if (!s.isEmpty()) {
                    result.add(s);
                }
            }
            return result;
        }
        String one = String.valueOf(value).trim();
        return one.isEmpty() ? List.of() : List.of(one);
    }
}
