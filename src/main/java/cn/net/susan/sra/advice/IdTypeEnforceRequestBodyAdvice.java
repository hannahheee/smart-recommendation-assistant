package cn.net.susan.sra.advice;

import cn.net.susan.sra.exception.BusinessException;
import cn.net.susan.sra.util.AssertUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Type;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import org.springframework.http.HttpStatus;

/**
 * 请求体验证切面
 * 强制校验 ID 字段（userId、cartItemId、productId）必须以字符串形式传递，避免前端 Number 精度丢失
 */
@ControllerAdvice
@Component
@RequiredArgsConstructor
@Slf4j
public class IdTypeEnforceRequestBodyAdvice extends RequestBodyAdviceAdapter {

    private static final Set<String> ID_FIELDS = Set.of("userId", "cartItemId", "productId");

    private final ObjectMapper objectMapper;

    /**
     * 执行 supports
     *
     * @param methodParameter 参数
     * @param targetType      参数
     * @param converterType   参数
     * @return 返回值
     */
    @Override
    public boolean supports(MethodParameter methodParameter, Type targetType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    /**
     * 执行 beforeBodyRead
     *
     * @param inputMessage  参数
     * @param parameter     参数
     * @param targetType    参数
     * @param converterType 参数
     * @return 返回值
     */
    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage inputMessage, MethodParameter parameter, Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converterType) throws IOException {
        MediaType contentType = inputMessage.getHeaders().getContentType();
        if (contentType == null || !MediaType.APPLICATION_JSON.isCompatibleWith(contentType)) {
            return inputMessage;
        }
        String body = readBodyAsString(inputMessage.getBody());
        if (body == null || body.isBlank()) {
            return wrap(body, inputMessage.getHeaders());
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            boolean ok = !containsNumericId(root);
            // ID 字段若以 number 传递会有精度丢失风险，这里统一拦截并抛出业务异常
            AssertUtil.isTrue(ok, HttpStatus.BAD_REQUEST, "INVALID_ID_TYPE", "ID字段必须以字符串形式传递，例如：\"1857355981847568400\"");
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            // 非JSON体或解析失败，交给后续转换器处理
            return wrap(body, inputMessage.getHeaders());
        }
        return wrap(body, inputMessage.getHeaders());
    }

    private boolean containsNumericId(JsonNode node) {
        if (node == null) {
            return false;
        }
        if (node.isObject()) {
            for (String field : ID_FIELDS) {
                JsonNode child = node.get(field);
                if (child != null && child.isNumber()) {
                    return true;
                }
            }
            var iter = node.fieldNames();
            while (iter.hasNext()) {
                String name = iter.next();
                if (containsNumericId(node.get(name))) {
                    return true;
                }
            }
            return false;
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                if (containsNumericId(item)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String readBodyAsString(InputStream is) throws IOException {
        if (is == null) {
            return null;
        }
        return new String(is.readAllBytes(), StandardCharsets.UTF_8);
    }

    private HttpInputMessage wrap(String body, HttpHeaders headers) {
        byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        return new HttpInputMessage() {
            /**
             * 获取 Body
             *
             * @return 返回值
             */
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(bytes);
            }

            /**
             * 获取 Headers
             *
             * @return 返回值
             */
            @Override
            public HttpHeaders getHeaders() {
                return headers;
            }
        };
    }

    private String abbreviate(String s, int max) {
        if (s == null || s.length() <= max) return s;
        return s.substring(0, max) + "...";
    }
}
