package com.risk.dshr.common;

/**
 * REST API 统一响应结构。
 *
 * @param code    业务响应码
 * @param message 响应消息
 * @param data    响应数据
 */
public record ApiResponse<T>(
        int code,
        String message,
        T data
) {

    /**
     * 成功响应。
     */
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(
                200,
                "success",
                data
        );
    }

    /**
     * 失败响应。
     */
    public static ApiResponse<Void> error(
            int code,
            String message
    ) {
        return new ApiResponse<>(
                code,
                message,
                null
        );
    }
}