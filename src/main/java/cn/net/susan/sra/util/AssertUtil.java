package cn.net.susan.sra.util;

import cn.net.susan.sra.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.lang.Nullable;
import org.springframework.util.CollectionUtils;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;

import java.util.Collection;

/**
 * 断言工具
 *
 * @author 苏三，该项目是知识星球：java突击队 的内部项目
 * @date 2024/1/9 下午4:00
 */
public abstract class AssertUtil {

    public static final String ASSERT_ERROR_CODE = "ERROR";

    private AssertUtil() {
    }

    /**
     * 断言业务状态
     * 不满足条件时抛出 {@link BusinessException}，由全局异常处理器统一转换为响应
     *
     * @param expression 断言表达式
     * @param message    失败提示
     */
    public static void state(boolean expression, String message) {
        if (!expression) {
            throw new BusinessException(ASSERT_ERROR_CODE, message);
        }
    }

    /**
     * 断言业务状态（带HTTP状态码与业务错误码）
     *
     * @param expression 断言表达式
     * @param httpStatus 期望返回的HTTP状态码
     * @param code       业务错误码
     * @param message    失败提示
     */
    public static void state(boolean expression, HttpStatus httpStatus, String code, String message) {
        if (!expression) {
            throw new BusinessException(httpStatus, code, message);
        }
    }

    /**
     * 断言为 true
     *
     * @param expression 断言表达式
     * @param message    失败提示
     */
    public static void isTrue(boolean expression, String message) {
        if (!expression) {
            throw new BusinessException(ASSERT_ERROR_CODE, message);
        }
    }

    /**
     * 断言为 true（带HTTP状态码与业务错误码）
     *
     * @param expression 断言表达式
     * @param httpStatus 期望返回的HTTP状态码
     * @param code       业务错误码
     * @param message    失败提示
     */
    public static void isTrue(boolean expression, HttpStatus httpStatus, String code, String message) {
        if (!expression) {
            throw new BusinessException(httpStatus, code, message);
        }
    }

    /**
     * 断言为 null
     *
     * @param object  断言对象
     * @param message 失败提示
     */
    public static void isNull(@Nullable Object object, String message) {
        if (object != null) {
            throw new BusinessException(ASSERT_ERROR_CODE, message);
        }
    }

    /**
     * 断言为 null（带HTTP状态码与业务错误码）
     *
     * @param object     断言对象
     * @param httpStatus 期望返回的HTTP状态码
     * @param code       业务错误码
     * @param message    失败提示
     */
    public static void isNull(@Nullable Object object, HttpStatus httpStatus, String code, String message) {
        if (object != null) {
            throw new BusinessException(httpStatus, code, message);
        }
    }

    /**
     * 断言非 null
     *
     * @param object  断言对象
     * @param message 失败提示
     */
    public static void notNull(@Nullable Object object, String message) {
        if (object == null) {
            throw new BusinessException(ASSERT_ERROR_CODE, message);
        }
    }

    /**
     * 断言非 null（带HTTP状态码与业务错误码）
     *
     * @param object     断言对象
     * @param httpStatus 期望返回的HTTP状态码
     * @param code       业务错误码
     * @param message    失败提示
     */
    public static void notNull(@Nullable Object object, HttpStatus httpStatus, String code, String message) {
        if (object == null) {
            throw new BusinessException(httpStatus, code, message);
        }
    }

    /**
     * 断言字符串有长度（允许空白字符串）
     *
     * @param text    断言文本
     * @param message 失败提示
     */
    public static void hasLength(@Nullable String text, String message) {
        if (!StringUtils.hasLength(text)) {
            throw new BusinessException(ASSERT_ERROR_CODE, message);
        }
    }

    /**
     * 断言字符串有文本（非空且包含非空白字符）
     *
     * @param text       断言文本
     * @param httpStatus 期望返回的HTTP状态码
     * @param code       业务错误码
     * @param message    失败提示
     */
    public static void hasText(@Nullable String text, HttpStatus httpStatus, String code, String message) {
        if (!StringUtils.hasText(text)) {
            throw new BusinessException(httpStatus, code, message);
        }
    }

/**
 * 执行 notEmpty
 *
 * @param collection 参数
 * @param message 参数
 */
    public static void notEmpty(@Nullable Collection<?> collection, String message) {
        if (CollectionUtils.isEmpty(collection)) {
            throw new BusinessException(ASSERT_ERROR_CODE, message);
        }
    }

/**
 * 执行 notEmpty
 *
 * @param collection 参数
 * @param httpStatus 参数
 * @param code 参数
 * @param message 参数
 */
    public static void notEmpty(@Nullable Collection<?> collection, HttpStatus httpStatus, String code, String message) {
        if (CollectionUtils.isEmpty(collection)) {
            throw new BusinessException(httpStatus, code, message);
        }
    }

/**
 * 执行 notEmpty
 *
 * @param array 参数
 * @param message 参数
 */
    public static void notEmpty(@Nullable Object[] array, String message) {
        if (ObjectUtils.isEmpty(array)) {
            throw new BusinessException(ASSERT_ERROR_CODE, message);
        }
    }

/**
 * 执行 notEmpty
 *
 * @param array 参数
 * @param httpStatus 参数
 * @param code 参数
 * @param message 参数
 */
    public static void notEmpty(@Nullable Object[] array, HttpStatus httpStatus, String code, String message) {
        if (ObjectUtils.isEmpty(array)) {
            throw new BusinessException(httpStatus, code, message);
        }
    }

/**
 * 执行 doesNotContain
 *
 * @param textToSearch 参数
 * @param substring 参数
 * @param message 参数
 */
    public static void doesNotContain(@Nullable String textToSearch, String substring, String message) {
        if (StringUtils.hasLength(textToSearch) && StringUtils.hasLength(substring) && textToSearch.contains(substring)) {
            throw new BusinessException(ASSERT_ERROR_CODE, message);
        }
    }

    /**
     * 直接抛出业务异常（推荐在统一断言/校验点使用）
     *
     * @param httpStatus 期望返回的HTTP状态码
     * @param code       业务错误码
     * @param message    错误信息
     */
    public static void fail(HttpStatus httpStatus, String code, String message) {
        throw new BusinessException(httpStatus, code, message);
    }

    /**
     * 直接抛出业务异常（默认400）
     *
     * @param code    业务错误码
     * @param message 错误信息
     */
    public static void fail(String code, String message) {
        throw new BusinessException(code, message);
    }
}
