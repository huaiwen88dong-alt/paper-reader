package com.paperreader.common.exception;
import com.paperreader.common.response.ApiResponse;
import com.paperreader.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> business(BusinessException ex, HttpServletRequest request) {
        return response(ex.getStatus().value(), ex.getCode(), ex.getMessage(), request);
    }
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            ConstraintViolationException.class, MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class})
    ResponseEntity<ApiResponse<Void>> invalid(Exception ex, HttpServletRequest request) {
        return response(400, 40001, "请求参数不合法", request);
    }
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ApiResponse<Void>> oversized(Exception ex, HttpServletRequest request) {
        return response(413,41301,"文件超过上传限制",request);
    }
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiResponse<Void>> media(Exception ex, HttpServletRequest request) {
        return response(415,41501,"请求类型不支持",request);
    }
    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiResponse<Void>> missing(Exception ex, HttpServletRequest request) {
        return response(404, 40401, "资源不存在", request);
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> unexpected(Exception ex, HttpServletRequest request) {
        log.error("requestId={} errorType={}", request.getAttribute(RequestIdFilter.ATTRIBUTE), ex.getClass().getSimpleName());
        return response(500, 50001, "服务内部错误", request);
    }
    private ResponseEntity<ApiResponse<Void>> response(int status, int code, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).body(ApiResponse.failure(code, message,
                (String) request.getAttribute(RequestIdFilter.ATTRIBUTE)));
    }
}
