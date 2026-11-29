package com.snx.takeaway.common;

public class BusinessException extends RuntimeException {
  public final int status;
  public final String code;

  public BusinessException(int status, String code, String message) {
    super(message);
    this.status = status;
    this.code = code;
  }

  public static BusinessException bad(String message) {
    return new BusinessException(400, "INVALID_ARGUMENT", message);
  }

  public static BusinessException conflict() {
    return new BusinessException(409, "ORDER_STATE_CONFLICT", "订单状态已变化，请刷新后重试");
  }

  public static BusinessException forbidden() {
    return new BusinessException(403, "FORBIDDEN", "无权访问此数据");
  }

  public static BusinessException missing() {
    return new BusinessException(404, "NOT_FOUND", "记录不存在");
  }

  public static void require(boolean valid, int status, String code, String message) {
    if (!valid) throw new BusinessException(status, code, message);
  }
}
