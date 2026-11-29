package com.snx.takeaway.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class GlobalExceptionHandler {
  @ExceptionHandler(BusinessException.class)
  public ResponseEntity<?> business(BusinessException e, HttpServletRequest r) {
    return ResponseEntity.status(e.status)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(
            Inputs.map(
                "type",
                "/probs/" + e.code.toLowerCase().replace('_', '-'),
                "title",
                e.code,
                "status",
                e.status,
                "code",
                e.code,
                "detail",
                e.getMessage(),
                "instance",
                r.getRequestURI()));
  }

  @ExceptionHandler({
    org.springframework.http.converter.HttpMessageNotReadableException.class,
    org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
    org.springframework.web.bind.MissingRequestHeaderException.class,
    org.springframework.web.bind.MethodArgumentNotValidException.class
  })
  public ResponseEntity<?> invalid(Exception e, HttpServletRequest r) {
    return business(BusinessException.bad("请求格式、必填字段或参数不正确"), r);
  }

  @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
  public ResponseEntity<?> notFound(Exception e, HttpServletRequest r) {
    return business(BusinessException.missing(), r);
  }

  @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<?> method(Exception e, HttpServletRequest r) {
    return business(new BusinessException(405, "METHOD_NOT_ALLOWED", "不支持此请求方法"), r);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<?> unexpected(Exception e, HttpServletRequest r) {
    org.slf4j.LoggerFactory.getLogger(getClass()).error("Request failed: {}", r.getRequestURI(), e);
    return business(new BusinessException(500, "INTERNAL_ERROR", "服务暂时不可用，请稍后重试"), r);
  }
}
