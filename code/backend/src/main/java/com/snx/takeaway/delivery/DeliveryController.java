package com.snx.takeaway.delivery;

import com.snx.takeaway.auth.LoginPrincipal;
import java.net.URI;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class DeliveryController {
  private final DeliveryService service;

  public DeliveryController(DeliveryService service) {
    this.service = service;
  }

  @GetMapping("/couriers")
  public Object couriers(@AuthenticationPrincipal LoginPrincipal p) {
    return service.couriers(p);
  }

  @GetMapping("/me/delivery-tasks")
  public Object tasks(
      @AuthenticationPrincipal LoginPrincipal p, @RequestParam Map<String, String> q) {
    return service.tasks(p, q);
  }

  @PostMapping("/orders/{no}/dispatch")
  public Object dispatch(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable String no,
      @RequestBody Map<String, Object> b,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    @SuppressWarnings("unchecked")
    var result = (Map<String, Object>) service.dispatch(p, no, b, key);
    return ResponseEntity.created(URI.create("/api/v1/delivery-tasks/" + result.get("id")))
        .body(result);
  }

  @PostMapping({
    "/delivery-tasks/{id}/pickup",
    "/delivery-tasks/{id}/deliver",
    "/delivery-tasks/{id}/fail"
  })
  public Object action(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable long id,
      @RequestBody(required = false) Map<String, Object> b,
      jakarta.servlet.http.HttpServletRequest req) {
    return service.action(
        p,
        id,
        req.getRequestURI().substring(req.getRequestURI().lastIndexOf('/') + 1),
        b == null ? Map.of() : b);
  }
}
