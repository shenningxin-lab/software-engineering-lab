package com.snx.takeaway.dish;

import com.snx.takeaway.auth.LoginPrincipal;
import java.net.URI;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shops/{shop}/dishes")
public class DishController {
  private final DishService service;

  public DishController(DishService service) {
    this.service = service;
  }

  @GetMapping
  public Object list(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable long shop,
      @RequestParam Map<String, String> q) {
    return service.list(p, shop, q);
  }

  @PostMapping
  public Object create(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable long shop,
      @RequestBody Map<String, Object> b) {
    @SuppressWarnings("unchecked")
    var dish = (Map<String, Object>) service.create(p, shop, b);
    return ResponseEntity.created(URI.create("/api/v1/shops/" + shop + "/dishes/" + dish.get("id")))
        .body(dish);
  }

  @PatchMapping("/{id}")
  public Object update(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable long shop,
      @PathVariable long id,
      @RequestBody Map<String, Object> b,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return service.update(p, shop, id, b, key);
  }
}
