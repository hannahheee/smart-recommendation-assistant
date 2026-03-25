package cn.net.susan.sra.handler;

import cn.net.susan.sra.domain.ApiResponse;
import cn.net.susan.sra.domain.BusinessException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
/**
 * Web 处理器：GlobalExceptionHandler
 */
public class GlobalExceptionHandler {

    /**
     * 处理Business
     *
     * @param ex 参数
     * @return 返回值
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException ex) {
        // AssertUtil/业务校验统一抛出 BusinessException，在这里统一转成 ApiResponse.fail 返回给前端
        HttpStatus status = ex.getHttpStatus() != null ? ex.getHttpStatus() : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(ApiResponse.fail(ex.getCode(), ex.getMessage()));
    }

    /**
     * 处理Validation
     *
     * @param ex 参数
     * @return 返回值
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String message = "参数错误";
        if (ex.getBindingResult() != null && ex.getBindingResult().hasErrors()) {
            FieldError fe = ex.getBindingResult().getFieldError();
            if (fe != null) {
                String defaultMessage = fe.getDefaultMessage();
                message = (defaultMessage == null || defaultMessage.isBlank()) ? ("参数错误: " + fe.getField()) : defaultMessage;
            }
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.fail("INVALID_PARAMS", message));
    }

    /**
     * 处理ConstraintViolation
     *
     * @param ex 参数
     * @return 返回值
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        String message = ex.getMessage() == null || ex.getMessage().isBlank() ? "参数错误" : ex.getMessage();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.fail("INVALID_PARAMS", message));
    }

    /**
     * 处理Unexpected
     *
     * @param ex 参数
     * @return 返回值
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiResponse.fail("INTERNAL_ERROR", "系统异常"));
    }
}
