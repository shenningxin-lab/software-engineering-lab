package com.snx.takeaway.idempotency;

import com.snx.takeaway.common.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

@Service
public class IdempotencyService {
  private final IdempotencyRepository repo;
  private final Json json;
  private final java.time.Clock clock;

  public IdempotencyService(IdempotencyRepository repo, Json json, java.time.Clock clock) {
    this.repo = repo;
    this.json = json;
    this.clock = clock;
  }

  public Object execute(
      String scope, Object request, Supplier<Object> snapshot, Supplier<Object> work) {
    String normalized = json.write(normalize(request));
    var row = repo.find(scope, clock.millis());
    if (row != null) {
      if (!normalized.equals(row.get("request_json")))
        throw new BusinessException(409, "IDEMPOTENCY_CONFLICT", "同一幂等键的请求参数不能更改");
      return json.read((String) row.get("response_json"));
    }
    Object cart = snapshot == null ? null : snapshot.get();
    Object result = work.get();
    repo.save(
        scope,
        hash(normalized),
        normalized,
        cart == null ? null : json.write(cart),
        json.write(result),
        clock.millis());
    return result;
  }

  private Object normalize(Object x) {
    if (x instanceof Map<?, ?> m) {
      var n = new TreeMap<String, Object>();
      m.forEach((k, v) -> n.put(k.toString(), normalize(v)));
      return n;
    }
    if (x instanceof List<?> l) return l.stream().map(this::normalize).toList();
    if (x instanceof Number n) return new BigDecimal(n.toString()).stripTrailingZeros();
    return x;
  }

  private String hash(String s) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
