package cn.net.susan.sra.util;

import cn.net.susan.sra.domain.ApiResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import org.slf4j.Logger;

public final class ClientResponseResolver {
    private ClientResponseResolver() {
    }

    public static <T> ApiResponse<T> data(
            Object raw,
            ObjectMapper objectMapper,
            Class<T> type,
            String defaultCode,
            String defaultMessage,
            boolean treatEmptyAsSuccess
    ) {
        ApiResponse<Object> base = generic(raw, objectMapper, defaultCode, defaultMessage, treatEmptyAsSuccess);
        if (base == null || !base.isSuccess()) {
            String code = base != null ? base.getCode() : defaultCode;
            String msg = base != null ? base.getMessage() : defaultMessage;
            return ApiResponse.fail(code, msg);
        }
        return ApiResponse.ok(convert(base.getData(), objectMapper, type));
    }

    public static ApiResponse<Integer> rows(
            Object raw,
            ObjectMapper objectMapper,
            String defaultCode,
            String defaultMessage,
            boolean treatEmptyAsSuccess
    ) {
        if (raw == null) {
            return treatEmptyAsSuccess ? ApiResponse.ok(0) : ApiResponse.fail(defaultCode, defaultMessage + "（空响应）");
        }
        if (raw instanceof Number n) {
            return ApiResponse.ok(n.intValue());
        }
        if (raw instanceof Boolean b) {
            return Boolean.TRUE.equals(b) ? ApiResponse.ok(1) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        ApiResponse<Object> base = generic(raw, objectMapper, defaultCode, defaultMessage, treatEmptyAsSuccess);
        if (base == null || !base.isSuccess()) {
            String code = base != null ? base.getCode() : defaultCode;
            String msg = base != null ? base.getMessage() : defaultMessage;
            return ApiResponse.fail(code, msg);
        }
        Integer rows = coerceInteger(base.getData(), objectMapper);
        return ApiResponse.ok(rows != null ? rows : 0);
    }

    /**
     * 执行 callData
     *
     * @param log                 参数
     * @param action              参数
     * @param userId              参数
     * @param remoteCall          参数
     * @param type                参数
     * @param objectMapper        参数
     * @param fallbackCode        参数
     * @param fallbackMessage     参数
     * @param treatEmptyAsSuccess 参数
     * @return 返回值
     */
    public static <T> ApiResponse<T> callData(
            Logger log,
            String action,
            Object userId,
            Supplier<Object> remoteCall,
            Class<T> type,
            ObjectMapper objectMapper,
            String fallbackCode,
            String fallbackMessage,
            boolean treatEmptyAsSuccess
    ) {
        try {
            Object raw = remoteCall.get();
            ApiResponse<Object> base = generic(raw, objectMapper, fallbackCode, fallbackMessage, treatEmptyAsSuccess);
            if (base != null && base.isSuccess()) {
                T data = convert(base.getData(), objectMapper, type);
                if (log != null) {
                    log.info("{} success, userId={}", action, userId);
                }
                return ApiResponse.ok(data);
            }
        } catch (Exception e) {
            if (log != null) {
                log.debug("{} failed, userId={}, err={}", action, userId, e.toString());
            }
        }
        if (log != null) {
            log.warn("{} failed, userId={}", action, userId);
        }
        return ApiResponse.fail(fallbackCode, fallbackMessage);
    }

    /**
     * 执行 callData
     *
     * @param log                 参数
     * @param action              参数
     * @param userId              参数
     * @param remoteCall          参数
     * @param typeRef             参数
     * @param objectMapper        参数
     * @param fallbackCode        参数
     * @param fallbackMessage     参数
     * @param treatEmptyAsSuccess 参数
     * @return 返回值
     */
    public static <T> ApiResponse<T> callData(
            Logger log,
            String action,
            Object userId,
            Supplier<Object> remoteCall,
            TypeReference<T> typeRef,
            ObjectMapper objectMapper,
            String fallbackCode,
            String fallbackMessage,
            boolean treatEmptyAsSuccess
    ) {
        try {
            Object raw = remoteCall.get();
            ApiResponse<Object> base = generic(raw, objectMapper, fallbackCode, fallbackMessage, treatEmptyAsSuccess);
            if (base != null && base.isSuccess()) {
                T data = convert(base.getData(), objectMapper, typeRef);
                if (log != null) {
                    log.info("{} success, userId={}", action, userId);
                }
                return ApiResponse.ok(data);
            }
        } catch (Exception e) {
            if (log != null) {
                log.debug("{} failed, userId={}, err={}", action, userId, e.toString());
            }
        }
        if (log != null) {
            log.warn("{} failed, userId={}", action, userId);
        }
        return ApiResponse.fail(fallbackCode, fallbackMessage);
    }

    /**
     * 执行 call
     *
     * @param log             参数
     * @param action          参数
     * @param userId          参数
     * @param remoteCall      参数
     * @param responseMapper  参数
     * @param fallbackCode    参数
     * @param fallbackMessage 参数
     * @return 返回值
     */
    public static <T> ApiResponse<T> call(
            Logger log,
            String action,
            Object userId,
            Supplier<Object> remoteCall,
            Function<Object, ApiResponse<T>> responseMapper,
            String fallbackCode,
            String fallbackMessage
    ) {
        return call(log, action, userId, remoteCall, responseMapper, null, fallbackCode, fallbackMessage);
    }

    /**
     * 执行 call
     *
     * @param log              参数
     * @param action           参数
     * @param userId           参数
     * @param remoteCall       参数
     * @param responseMapper   参数
     * @param nonSuccessMapper 参数
     * @param fallbackCode     参数
     * @param fallbackMessage  参数
     * @return 返回值
     */
    public static <T> ApiResponse<T> call(
            Logger log,
            String action,
            Object userId,
            Supplier<Object> remoteCall,
            Function<Object, ApiResponse<T>> responseMapper,
            Function<ApiResponse<T>, ApiResponse<T>> nonSuccessMapper,
            String fallbackCode,
            String fallbackMessage
    ) {
        try {
            Object raw = remoteCall.get();
            ApiResponse<T> resp = responseMapper.apply(raw);
            if (resp != null && resp.isSuccess()) {
                if (log != null) {
                    log.info("{} success, userId={}", action, userId);
                }
                return resp;
            }
            if (resp != null && nonSuccessMapper != null) {
                ApiResponse<T> mapped = nonSuccessMapper.apply(resp);
                if (mapped != null) {
                    return mapped;
                }
            }
        } catch (Exception e) {
            if (log != null) {
                log.debug("{} failed, userId={}, err={}", action, userId, e.toString());
            }
        }
        if (log != null) {
            log.warn("{} failed, userId={}", action, userId);
        }
        return ApiResponse.fail(fallbackCode, fallbackMessage);
    }

    /**
     * 执行 generic
     *
     * @param raw                 参数
     * @param objectMapper        参数
     * @param defaultCode         参数
     * @param defaultMessage      参数
     * @param treatEmptyAsSuccess 参数
     * @return 返回值
     */
    public static ApiResponse<Object> generic(Object raw, ObjectMapper objectMapper, String defaultCode, String defaultMessage, boolean treatEmptyAsSuccess) {
        if (raw == null) {
            return treatEmptyAsSuccess ? ApiResponse.ok(null) : ApiResponse.fail(defaultCode, defaultMessage + "（空响应）");
        }
        if (raw instanceof Boolean b) {
            if (Boolean.TRUE.equals(b)) {
                return ApiResponse.ok(true);
            }
            return ApiResponse.fail(defaultCode, defaultMessage);
        }
        if (raw instanceof Number n) {
            return n.intValue() >= 0 ? ApiResponse.ok(n) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        try {
            JsonNode node = objectMapper.valueToTree(raw);
            if (node == null || node.isNull() || node.isMissingNode()) {
                return treatEmptyAsSuccess ? ApiResponse.ok(null) : ApiResponse.fail(defaultCode, defaultMessage + "（空响应）");
            }
            if (!node.isObject()) {
                return ApiResponse.ok(raw);
            }

            JsonNode codeNode = node.get("code");
            String codeText = (codeNode == null || codeNode.isNull() || codeNode.isMissingNode()) ? null : codeNode.asText();
            Integer codeNum = parseHttpLikeCode(codeNode, codeText);
            if (codeNum != null && codeNum >= 400) {
                String message = extractText(node.get("message"));
                String c = codeText != null ? codeText : String.valueOf(codeNum);
                return ApiResponse.fail(c, message != null ? message : defaultMessage);
            }

            JsonNode successNode = node.get("success");
            Boolean success = (successNode != null && successNode.isBoolean()) ? successNode.booleanValue() : null;
            if (Boolean.FALSE.equals(success)) {
                String message = extractText(node.get("message"));
                return ApiResponse.fail(codeText != null ? codeText : defaultCode, message != null ? message : defaultMessage);
            }

            JsonNode dataNode = node.has("data") ? node.get("data") : (node.has("result") ? node.get("result") : node);
            if (dataNode == null || dataNode.isMissingNode() || dataNode.isNull()) {
                return ApiResponse.ok(null);
            }
            return ApiResponse.ok(dataNode);
        } catch (Exception e) {
            return ApiResponse.ok(raw);
        }
    }

    private static <T> T convert(Object value, ObjectMapper objectMapper, Class<T> type) {
        if (value == null) {
            return null;
        }
        if (type.isInstance(value)) {
            return type.cast(value);
        }
        return objectMapper.convertValue(value, type);
    }

    private static <T> T convert(Object value, ObjectMapper objectMapper, TypeReference<T> typeRef) {
        if (value == null) {
            return null;
        }
        return objectMapper.convertValue(value, typeRef);
    }

    private static Integer coerceInteger(Object value, ObjectMapper objectMapper) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value instanceof Boolean b) {
            return Boolean.TRUE.equals(b) ? 1 : 0;
        }
        if (value instanceof JsonNode node) {
            if (node.isNumber()) {
                return node.intValue();
            }
            if (node.isBoolean()) {
                return node.booleanValue() ? 1 : 0;
            }
            if (node.isTextual()) {
                try {
                    return Integer.parseInt(node.asText().trim());
                } catch (Exception e) {
                    return null;
                }
            }
            return null;
        }
        if (value instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (Exception e) {
                return null;
            }
        }
        try {
            return objectMapper.convertValue(value, Integer.class);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 执行 orderSubmit
     *
     * @param raw            参数
     * @param objectMapper   参数
     * @param defaultCode    参数
     * @param defaultMessage 参数
     * @return 返回值
     */
    public static ApiResponse<String> orderSubmit(Object raw, ObjectMapper objectMapper, String defaultCode, String defaultMessage) {
        ApiResponse<Object> base = generic(raw, objectMapper, defaultCode, defaultMessage, false);
        if (base == null || !base.isSuccess()) {
            if (base != null && isServerErrorCode(base.getCode())) {
                return ApiResponse.fail(defaultCode, defaultMessage);
            }
            return base != null ? ApiResponse.fail(base.getCode(), base.getMessage()) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        Object data = base.getData();
        if (data == null) {
            return ApiResponse.ok(null);
        }
        if (data instanceof JsonNode node) {
            String id = extractFirstText(node, List.of("orderNo", "orderSn", "sn", "orderId", "id"));
            return ApiResponse.ok(id);
        }
        if (data instanceof String s) {
            return ApiResponse.ok(s);
        }
        try {
            JsonNode node = objectMapper.valueToTree(data);
            String id = extractFirstText(node, List.of("orderNo", "orderSn", "sn", "orderId", "id"));
            return ApiResponse.ok(id);
        } catch (Exception e) {
            return ApiResponse.ok(String.valueOf(data));
        }
    }

    /**
     * 执行 okBoolean
     *
     * @param raw                 参数
     * @param objectMapper        参数
     * @param defaultCode         参数
     * @param defaultMessage      参数
     * @param treatEmptyAsSuccess 参数
     * @return 返回值
     */
    public static ApiResponse<Boolean> okBoolean(Object raw, ObjectMapper objectMapper, String defaultCode, String defaultMessage, boolean treatEmptyAsSuccess) {
        if (raw == null) {
            return treatEmptyAsSuccess ? ApiResponse.ok(true) : ApiResponse.fail(defaultCode, defaultMessage + "（空响应）");
        }
        if (raw instanceof Boolean b) {
            return Boolean.TRUE.equals(b) ? ApiResponse.ok(true) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        ApiResponse<Object> base = generic(raw, objectMapper, defaultCode, defaultMessage, treatEmptyAsSuccess);
        if (base == null || !base.isSuccess()) {
            String code = base != null ? base.getCode() : defaultCode;
            String msg = base != null ? base.getMessage() : defaultMessage;
            return ApiResponse.fail(code, msg);
        }
        Object data = base.getData();
        if (data instanceof JsonNode node) {
            if (node.isBoolean() && !node.booleanValue()) {
                return ApiResponse.fail(defaultCode, defaultMessage);
            }
            if (node.isNumber() && node.intValue() == 0) {
                return ApiResponse.fail(defaultCode, defaultMessage);
            }
        }
        return ApiResponse.ok(true);
    }

    /**
     * 执行 delete
     *
     * @param raw            参数
     * @param objectMapper   参数
     * @param defaultCode    参数
     * @param defaultMessage 参数
     * @return 返回值
     */
    public static ApiResponse<Boolean> delete(Object raw, ObjectMapper objectMapper, String defaultCode, String defaultMessage) {
        if (raw instanceof Boolean b) {
            return Boolean.TRUE.equals(b) ? ApiResponse.ok(true) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        if (raw instanceof Number n) {
            return n.intValue() >= 0 ? ApiResponse.ok(true) : ApiResponse.fail(defaultCode, defaultMessage);
        }
        ApiResponse<Object> base = generic(raw, objectMapper, defaultCode, defaultMessage, true);
        if (base == null || !base.isSuccess()) {
            String code = base != null ? base.getCode() : defaultCode;
            String msg = base != null ? base.getMessage() : defaultMessage;
            return ApiResponse.fail(code, msg);
        }
        return ApiResponse.ok(true);
    }

    private static String extractText(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        String s = node.asText();
        return s == null ? null : s.trim();
    }

    private static String extractFirstText(JsonNode node, List<String> keys) {
        if (node == null || keys == null || !node.isObject()) {
            return null;
        }
        for (String k : keys) {
            String v = extractText(node.get(k));
            if (v != null && !v.isEmpty()) {
                return v;
            }
        }
        return null;
    }

    private static boolean isServerErrorCode(String code) {
        Integer n = parseHttpLikeCode(null, code);
        return n != null && n >= 500;
    }

    private static Integer parseHttpLikeCode(JsonNode codeNode, String codeText) {
        if (codeNode != null && codeNode.isNumber()) {
            return codeNode.intValue();
        }
        String s = codeText != null ? codeText.trim() : null;
        if (s == null || s.isEmpty()) {
            return null;
        }
        if ("OK".equalsIgnoreCase(s) || "SUCCESS".equalsIgnoreCase(s)) {
            return 200;
        }
        int sign = 1;
        String v = s;
        if (v.startsWith("+")) {
            v = v.substring(1);
        } else if (v.startsWith("-")) {
            sign = -1;
            v = v.substring(1);
        }
        if (v.isEmpty() || !v.chars().allMatch(Character::isDigit)) {
            return null;
        }
        try {
            return Integer.parseInt(v) * sign;
        } catch (Exception e) {
            return null;
        }
    }
}
