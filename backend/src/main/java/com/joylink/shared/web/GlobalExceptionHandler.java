package com.joylink.shared.web;

import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.response.ErrorResponse;
import com.joylink.shared.web.response.ValidationError;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Object> business(BusinessException ex, HttpServletRequest request) {
        return error(ex.getCode(), ex.getPublicMessage(), request);
    }

    @ExceptionHandler({BadCredentialsException.class, UsernameNotFoundException.class})
    public ResponseEntity<Object> invalidCredentials(Exception ex, HttpServletRequest request) {
        return error(ErrorCode.INVALID_CREDENTIALS, null, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpected(Exception ex, HttpServletRequest request) throws Exception {
        // 身份不足和权限拒绝交回安全链；认证器配置等内部故障仍按 500 处理。
        if (ex instanceof AccessDeniedException || ex instanceof AuthenticationCredentialsNotFoundException
                || ex instanceof InsufficientAuthenticationException) {
            throw ex;
        }
        logUnexpected(ex, request);
        return error(ErrorCode.INTERNAL_ERROR, null, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var details = ex.getAllErrors().stream().map(this::validationDetail).distinct().toList();
        var body = ErrorResponse.of(ErrorCode.VALIDATION_FAILED, null, details,
                RequestIdFilter.requestId(((ServletWebRequest) request).getRequest()));
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            logUnexpected(ex, ((ServletWebRequest) request).getRequest());
        }
        return super.handleExceptionInternal(ex, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        var servlet = (ServletWebRequest) request;
        if (!(body instanceof ErrorResponse)) {
            ErrorCode code = ErrorCode.fromHttpStatus(status.value());
            if (code != null) {
                body = ErrorResponse.of(code, RequestIdFilter.requestId(servlet.getRequest()));
            }
        }
        // HEAD 不带响应体；406 表示无法提供客户端要求的格式。
        if ("HEAD".equals(servlet.getRequest().getMethod()) || status.value() == 406) body = null;
        return super.createResponseEntity(body, headers, status, request);
    }

    private ValidationError validationDetail(ObjectError error) {
        String field = error instanceof FieldError fe ? fe.getField() : null;
        String message = error instanceof FieldError fe && fe.isBindingFailure()
                ? "字段类型不正确" : error.getDefaultMessage();
        return new ValidationError(field, message);
    }

    private ResponseEntity<Object> error(ErrorCode code, String message, HttpServletRequest request) {
        var body = ErrorResponse.of(code, message, List.of(), RequestIdFilter.requestId(request));
        return createResponseEntity(body, HttpHeaders.EMPTY, HttpStatusCode.valueOf(code.getHttpStatus()),
                new ServletWebRequest(request));
    }

    private void logUnexpected(Throwable failure, HttpServletRequest request) {
        // 异常消息可能含 SQL 参数或凭据，仅记录类型和代码位置。
        log.error("Request failed requestId={} exception={} stack={}", RequestIdFilter.requestId(request),
                failure.getClass().getName(), Arrays.toString(failure.getStackTrace()));
    }
}
