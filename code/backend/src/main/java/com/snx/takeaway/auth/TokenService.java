package com.snx.takeaway.auth;

import com.snx.takeaway.common.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class TokenService {
  private final byte[] secret;
  private final Db db;
  private final java.time.Clock clock;

  public TokenService(
      Db db,
      java.time.Clock clock,
      @Value("${app.token-secret:}") String configured,
      @Value("${app.database}") String path)
      throws Exception {
    this.db = db;
    this.clock = clock;
    if (!configured.isBlank()) {
      if (configured.length() < 32) throw new IllegalArgumentException("TOKEN_SECRET 至少 32 字符");
      secret = configured.getBytes(StandardCharsets.UTF_8);
    } else {
      Path key = Path.of(path).toAbsolutePath().resolveSibling("token.key");
      if (!Files.exists(key)) {
        byte[] random = new byte[48];
        new SecureRandom().nextBytes(random);
        Files.writeString(
            key, Base64.getEncoder().encodeToString(random), StandardOpenOption.CREATE_NEW);
      }
      secret = Base64.getDecoder().decode(Files.readString(key).trim());
    }
  }

  public String issue(long id, long version, long expires) {
    String payload = id + ":" + version + ":" + expires;
    String data =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    return data + "." + sign(data);
  }

  public String sign(String text) {
    try {
      Mac m = Mac.getInstance("HmacSHA256");
      m.init(new SecretKeySpec(secret, "HmacSHA256"));
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(m.doFinal(text.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  public LoginPrincipal authenticate(String token) {
    try {
      String[] parts = token.split("\\.");
      if (parts.length != 2
          || !MessageDigest.isEqual(
              sign(parts[0]).getBytes(StandardCharsets.UTF_8),
              parts[1].getBytes(StandardCharsets.UTF_8))) throw new Exception();
      String[] p =
          new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8).split(":");
      long id = Long.parseLong(p[0]),
          version = Long.parseLong(p[1]),
          expires = Long.parseLong(p[2]);
      if (clock.millis() >= expires) throw new Exception();
      var u =
          db.one(
              "SELECT u.*,s.id AS shop_id FROM users u LEFT JOIN shops s ON s.merchant_id=u.id"
                  + " WHERE u.id=?",
              id);
      if (!"ENABLED".equals(u.get("status")))
        throw new BusinessException(403, "ACCOUNT_DISABLED", "账号已停用");
      if (Db.n(u, "token_version") != version) throw new Exception();
      return LoginPrincipal.from(u);
    } catch (BusinessException e) {
      if (e.status == 403) throw e;
      throw unauthorized();
    } catch (Exception e) {
      throw unauthorized();
    }
  }

  private BusinessException unauthorized() {
    return new BusinessException(401, "BAD_CREDENTIALS", "登录已失效，请重新登录");
  }
}
