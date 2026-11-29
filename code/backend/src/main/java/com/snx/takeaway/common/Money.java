package com.snx.takeaway.common;

import java.math.BigDecimal;

public final class Money {
  private Money() {}

  public static long cents(Object value) {
    try {
      long n = new BigDecimal(String.valueOf(value)).movePointRight(2).longValueExact();
      if (n <= 0 || n > 100_000_000) throw new Exception();
      return n;
    } catch (Exception e) {
      throw new BusinessException(422, "INVALID_PRICE", "价格须大于 0，最多两位小数且不超过 100 万元");
    }
  }

  public static BigDecimal yuan(Object cents) {
    return BigDecimal.valueOf(((Number) cents).longValue(), 2);
  }
}
