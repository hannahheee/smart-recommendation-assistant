package cn.net.susan.sra.exception;

import org.springframework.http.HttpStatus;

/**
 * 业务异常
 * 用于携带业务错误码与期望返回的HTTP状态码
 */
public class BusinessException extends RuntimeException {
    /**
     * 业务错误码
     */
    private final String code;

    /**
     * HTTP状态码
     */
    private final HttpStatus httpStatus;

    /**
     * 构造业务异常
     *
     * @param httpStatus HTTP状态码
     * @param code       业务错误码
     * @param message    错误信息
     */
    public BusinessException(HttpStatus httpStatus, String code, String message) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    /**
     * 构造业务异常（默认400）
     *
     * @param code    业务错误码
     * @param message 错误信息
     */
    public BusinessException(String code, String message) {
        this(HttpStatus.BAD_REQUEST, code, message);
    }

    /**
     * 获取业务错误码
     *
     * @return 业务错误码
     */
    public String getCode() {
        return code;
    }

    /**
     * 获取HTTP状态码
     *
     * @return HTTP状态码
     */
    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
