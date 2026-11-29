package com.snx.takeaway.user;

import com.snx.takeaway.auth.LoginPrincipal;
import java.net.URI;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
  private final UserService users;

  public UserController(UserService users) {
    this.users = users;
  }

  @GetMapping
  public Object list(
      @AuthenticationPrincipal LoginPrincipal p, @RequestParam Map<String, String> q) {
    return users.list(p, q);
  }

  @PostMapping
  public Object create(
      @AuthenticationPrincipal LoginPrincipal p, @RequestBody Map<String, Object> b) {
    var u = users.create(p, b, false);
    return ResponseEntity.created(URI.create("/api/v1/users/" + u.get("id"))).body(u);
  }

  @PatchMapping("/{id}")
  public Object patch(
      @AuthenticationPrincipal LoginPrincipal p,
      @PathVariable long id,
      @RequestBody Map<String, Object> b) {
    return users.update(p, id, b);
  }
}
