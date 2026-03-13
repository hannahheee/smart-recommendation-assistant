package cn.net.susan.sra.handler;

import cn.net.susan.sra.domain.ApiResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Type;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 统一成功响应封装处理
 * 排除 PageController 与已返回 ApiResponse/ResponseEntity 的场景，避免重复包裹
 * 对于 String 返回类型，统一序列化为 JSON 输出
 */
@RestControllerAdvice
public class ApiResponseBodyAdvice implements ResponseBodyAdvice<Object> {

    private final ObjectMapper objectMapper;

    /**
     * 构造方法
     *
     * @param objectMapper Jackson 对象映射器
     */
    public ApiResponseBodyAdvice(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    /**
     * 判断是否需要对返回值进行统一封装
     *
     * @param returnType    方法返回类型信息
     * @param converterType 消息转换器类型
     * @return true 表示需要封装
     */
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        if (returnType == null) {
            return false;
        }
        Class<?> controllerClass = returnType.getContainingClass();
        if (controllerClass != null && "PageController".equals(controllerClass.getSimpleName())) {
            return false;
        }
        Class<?> parameterType = returnType.getParameterType();
        if (ApiResponse.class.isAssignableFrom(parameterType)) {
            return false;
        }
        if (ResponseEntity.class.isAssignableFrom(parameterType)) {
            return false;
        }
        return true;
    }

    @Override
    /**
     * 在响应写出前进行统一包装与字符串序列化处理
     *
     * @param body                   原始返回值
     * @param returnType             方法返回类型信息
     * @param selectedContentType    内容类型
     * @param selectedConverterType  消息转换器类型
     * @param request                请求
     * @param response               响应
     * @return 处理后的返回值
     */
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest request,
            ServerHttpResponse response
    ) {
        if (body instanceof ApiResponse<?> || body instanceof ResponseEntity<?>) {
            return body;
        }
        ApiResponse<Object> wrapped = ApiResponse.ok(body);

        if (StringHttpMessageConverter.class.isAssignableFrom(selectedConverterType)) {
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            try {
                return objectMapper.writeValueAsString(wrapped);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Failed to serialize ApiResponse", e);
            }
        }

        Type genericParameterType = returnType != null ? returnType.getGenericParameterType() : null;
        if (genericParameterType == String.class) {
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            try {
                return objectMapper.writeValueAsString(wrapped);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Failed to serialize ApiResponse", e);
            }
        }

        return wrapped;
    }
}
