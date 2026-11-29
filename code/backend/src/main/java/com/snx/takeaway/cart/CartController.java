package com.snx.takeaway.cart;

import com.snx.takeaway.auth.LoginPrincipal;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me/cart")
public class CartController {
  private final CartService service;

  public CartController(CartService service) {
    this.service = service;
  }

  @GetMapping
  public Object get(@AuthenticationPrincipal LoginPrincipal p) {
    return service.get(p);
  }

  @PutMapping
  public Object replace(
      @AuthenticationPrincipal LoginPrincipal p, @RequestBody Map<String, Object> b) {
    return service.replace(p, b);
  }
}
