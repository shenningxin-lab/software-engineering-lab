package com.snx.takeaway.auth;

import com.snx.takeaway.user.*;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
  private final AuthService auth;
  private final UserService service;
  private final UserRepository users;

  public AuthController(AuthService auth, UserService service, UserRepository users) {
    this.auth = auth;
    this.service = service;
    this.users = users;
  }

  @PostMapping("/auth/login")
  public Object login(@RequestBody Map<String, Object> b, HttpServletRequest request) {
    return auth.login(b, request.getRemoteAddr());
  }

  @PostMapping("/auth/register")
  public Object register(@RequestBody Map<String, Object> b) {
    var u = service.create(null, b, true);
    return ResponseEntity.created(URI.create("/api/v1/users/" + u.get("id"))).body(u);
  }

  @GetMapping("/me")
  public Object me(@AuthenticationPrincipal LoginPrincipal p) {
    return users.view(p.id());
  }

  @PatchMapping("/me/password")
  public Object password(
      @AuthenticationPrincipal LoginPrincipal p, @RequestBody Map<String, Object> b) {
    service.changePassword(p, b);
    return ResponseEntity.noContent().build();
  }
}
