package cn.net.susan.sra.domain;

/**
 * 统一接口响应包装
 * 用于标准化 success/code/message/data 四元组结构
 *
 * @param <T> 响应数据类型
 */
public class ApiResponse<T> {
    /**
     * 是否成功
     */
    private boolean success;

    /**
     * 错误码或业务码
     */
    private String code;

    /**
     * 提示信息
     */
    private String message;

    /**
     * 响应数据
     */
    private T data;

    /**
     * 构造成功响应
     *
     * @param data 响应数据
     * @return success=true 的响应对象
     */
    public static <T> ApiResponse<T> ok(T data) {
        ApiResponse<T> resp = new ApiResponse<>();
        resp.setSuccess(true);
        resp.setCode("OK");
        resp.setMessage("success");
        resp.setData(data);
        return resp;
    }

    /**
     * 构造失败响应
     *
     * @param code    业务错误码
     * @param message 错误提示
     * @return success=false 的响应对象
     */
    public static <T> ApiResponse<T> fail(String code, String message) {
        ApiResponse<T> resp = new ApiResponse<>();
        resp.setSuccess(false);
        resp.setCode(code);
        resp.setMessage(message);
        resp.setData(null);
        return resp;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}
