package com.snx.takeaway.shop;

import com.snx.takeaway.auth.LoginPrincipal;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shops")
public class ShopController {
  private final ShopService service;

  public ShopController(ShopService service) {
    this.service = service;
  }

  @GetMapping
  public Object list(
      @AuthenticationPrincipal LoginPrincipal p, @RequestParam Map<String, String> q) {
    return service.list(p, q);
  }

  @GetMapping("/{id}")
  public Object detail(@AuthenticationPrincipal LoginPrincipal p, @PathVariable long id) {
    return service.detail(p, id);
  }

  @PatchMapping("/{id}")
  public Object update(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable long id,
      @RequestBody Map<String, Object> b) {
    return service.update(p, id, b);
  }
}
