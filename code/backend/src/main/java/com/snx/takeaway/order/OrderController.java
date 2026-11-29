package com.snx.takeaway.order;

import com.snx.takeaway.auth.LoginPrincipal;
import java.net.URI;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
  private final OrderService service;
  private final OrderQueryService queries;

  public OrderController(OrderService service, OrderQueryService queries) {
    this.service = service;
    this.queries = queries;
  }

  @PostMapping("/quote")
  public Object quote(
      @AuthenticationPrincipal LoginPrincipal p, @RequestBody Map<String, Object> b) {
    return service.quote(p, b);
  }

  @PostMapping
  public Object create(
      @AuthenticationPrincipal LoginPrincipal p,
      @RequestBody Map<String, Object> b,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    @SuppressWarnings("unchecked")
    var result = (Map<String, Object>) service.create(p, b, key);
    return ResponseEntity.created(URI.create("/api/v1/orders/" + result.get("orderNo")))
        .body(result);
  }

  @GetMapping
  public Object list(
      @AuthenticationPrincipal LoginPrincipal p, @RequestParam Map<String, String> q) {
    return queries.list(p, q);
  }

  @GetMapping("/summary")
  public Object summary(@AuthenticationPrincipal LoginPrincipal p) {
    return queries.summary(p);
  }

  @GetMapping("/{no}")
  public Object detail(@AuthenticationPrincipal LoginPrincipal p, @PathVariable String no) {
    return queries.detail(p, no);
  }

  @PostMapping({"/{no}/pay", "/{no}/accept", "/{no}/complete-cooking"})
  public Object action(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable String no,
      jakarta.servlet.http.HttpServletRequest req) {
    return service.action(
        p, no, req.getRequestURI().substring(req.getRequestURI().lastIndexOf('/') + 1));
  }

  @PostMapping("/{no}/cancel")
  public Object cancel(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable String no,
      @RequestBody Map<String, Object> b) {
    return service.cancel(p, no, b);
  }
}
