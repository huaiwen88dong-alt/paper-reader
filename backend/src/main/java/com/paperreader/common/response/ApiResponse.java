package com.paperreader.common.response;
public record ApiResponse<T>(int code, String message, T data, String requestId) {
    public static <T> ApiResponse<T> success(T data, String requestId) {
        return new ApiResponse<>(0, "OK", data, requestId);
    }
    public static ApiResponse<Void> failure(int code, String message, String requestId) {
        return new ApiResponse<>(code, message, null, requestId);
    }
}
