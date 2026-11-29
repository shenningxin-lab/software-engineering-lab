package com.snx.takeaway.common;

import java.math.BigDecimal;
import java.util.*;

public final class Inputs {
  private Inputs() {}

  public static String text(Map<String, ?> b, String key) {
    Object v = b.get(key);
    if (!(v instanceof String s) || s.isBlank()) throw BusinessException.bad("请填写 " + key);
    return s.trim();
  }

  public static String optional(Map<String, ?> b, String key) {
    Object v = b.get(key);
    if (v == null) return null;
    if (!(v instanceof String)) throw BusinessException.bad(key + " 必须为文本");
    return (String) v;
  }

  public static long integer(Map<String, ?> b, String key) {
    try {
      return new BigDecimal(String.valueOf(b.get(key))).longValueExact();
    } catch (Exception e) {
      throw BusinessException.bad(key + " 必须为整数");
    }
  }

  public static double number(Map<String, ?> b, String key) {
    try {
      double d = Double.parseDouble(String.valueOf(b.get(key)));
      if (!Double.isFinite(d)) throw new Exception();
      return d;
    } catch (Exception e) {
      throw BusinessException.bad(key + " 必须为数字");
    }
  }

  public static boolean bool(Map<String, ?> b, String key) {
    if (!(b.get(key) instanceof Boolean v)) throw BusinessException.bad(key + " 必须为布尔值");
    return v;
  }

  public static String choice(String value, String... allowed) {
    if (!Arrays.asList(allowed).contains(value)) throw BusinessException.bad("未知枚举值：" + value);
    return value;
  }

  public static long id(Map<String, ?> b, String k) {
    long v = integer(b, k);
    if (v <= 0) throw BusinessException.bad(k + " 必须为正整数");
    return v;
  }

  @SuppressWarnings("unchecked")
  public static Map<String, Object> object(Map<String, ?> b, String k) {
    if (!(b.get(k) instanceof Map)) throw BusinessException.bad(k + " 必须为对象");
    return (Map<String, Object>) b.get(k);
  }

  @SuppressWarnings("unchecked")
  public static List<Map<String, Object>> items(Map<String, ?> b) {
    if (!(b.get("items") instanceof List<?> l) || l.stream().anyMatch(x -> !(x instanceof Map)))
      throw BusinessException.bad("items 必须为数组");
    return (List<Map<String, Object>>) l;
  }

  public static String key(String key) {
    try {
      return UUID.fromString(key).toString();
    } catch (Exception e) {
      throw BusinessException.bad("需要 UUID 格式的 Idempotency-Key");
    }
  }

  public static Map<String, Object> map(Object... kv) {
    Map<String, Object> m = new LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
    return m;
  }

  public static int limit(Map<String, String> q) {
    int n = intQuery(q, "limit", 20);
    if (n < 1 || n > 100) throw BusinessException.bad("limit 为 1～100");
    return n;
  }

  public static int offset(Map<String, String> q) {
    int n = intQuery(q, "offset", 0);
    if (n < 0) throw BusinessException.bad("offset 不能为负");
    return n;
  }

  private static int intQuery(Map<String, String> q, String k, int d) {
    try {
      return q.containsKey(k) ? Integer.parseInt(q.get(k)) : d;
    } catch (Exception e) {
      throw BusinessException.bad(k + " 必须为整数");
    }
  }
}
