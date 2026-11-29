package com.snx.takeaway.auth;

import com.snx.takeaway.audit.AuditRepository;
import com.snx.takeaway.common.*;
import com.snx.takeaway.user.UserRepository;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
  private final UserRepository users;
  private final TokenService tokens;
  private final PasswordEncoder passwords;
  private final Db db;
  private final AuditRepository audit;
  private final SqliteTransactions tx;
  private final java.time.Clock clock;

  private record Attempt(int count, long since) {}

  private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

  public AuthService(
      UserRepository users,
      TokenService tokens,
      PasswordEncoder passwords,
      Db db,
      AuditRepository audit,
      SqliteTransactions tx,
      java.time.Clock clock) {
    this.users = users;
    this.tokens = tokens;
    this.passwords = passwords;
    this.db = db;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
  }

  public Map<String, Object> login(Map<String, Object> b, String remote) {
    String username = Inputs.text(b, "username"),
        password = Inputs.text(b, "password"),
        key = remote + ":" + username;
    long now = clock.millis();
    if (attempts.size() > 10000)
      attempts.entrySet().removeIf(e -> now - e.getValue().since > 60000);
    Attempt attempt = attempts.get(key);
    if (attempt != null && now - attempt.since < 60000 && attempt.count >= 10)
      throw new BusinessException(429, "RATE_LIMITED", "尝试过多，请一分钟后重试");
    var u = users.byName(username);
    if (u == null || !passwords.matches(password, (String) u.get("password_hash"))) {
      attempts.compute(
          key,
          (k, v) ->
              v == null || now - v.since >= 60000
                  ? new Attempt(1, now)
                  : new Attempt(v.count + 1, v.since));
      throw new BusinessException(401, "BAD_CREDENTIALS", "用户名或密码不正确");
    }
    if (!"ENABLED".equals(u.get("status")))
      throw new BusinessException(403, "ACCOUNT_DISABLED", "账号已停用");
    attempts.remove(key);
    long id = Db.n(u, "id"), expires = now + db.config("token_ttl_hours") * 3600000;
    var view = users.view(id);
    tx.run(() -> audit.record(LoginPrincipal.from(users.raw(id)), "LOGIN", "USER", id, "登录"));
    return Inputs.map(
        "token",
        tokens.issue(id, Db.n(u, "token_version"), expires),
        "expiresAt",
        Times.iso(expires),
        "user",
        view);
  }
}
