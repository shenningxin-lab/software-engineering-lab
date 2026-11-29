package com.snx.takeaway.auth;

import com.snx.takeaway.common.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class TokenAuthenticationFilter extends OncePerRequestFilter {
  private final TokenService tokens;
  private final Json json;

  public TokenAuthenticationFilter(TokenService tokens, Json json) {
    this.tokens = tokens;
    this.json = json;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
    if (!req.getRequestURI().startsWith("/api/")
        || req.getRequestURI().equals("/api/v1/auth/login")
        || req.getRequestURI().equals("/api/v1/auth/register")
        || req.getMethod().equals("OPTIONS")) {
      chain.doFilter(req, res);
      return;
    }
    try {
      String h = req.getHeader("Authorization");
      if (h == null || !h.startsWith("Bearer "))
        throw new BusinessException(401, "BAD_CREDENTIALS", "请先登录");
      var p = tokens.authenticate(h.substring(7));
      SecurityContextHolder.getContext()
          .setAuthentication(
              new UsernamePasswordAuthenticationToken(
                  p, null, List.of(new SimpleGrantedAuthority("ROLE_" + p.role()))));
    } catch (BusinessException e) {
      res.setStatus(e.status);
      res.setContentType("application/problem+json;charset=UTF-8");
      res.getWriter()
          .write(
              json.write(
                  Inputs.map(
                      "type",
                      "/probs/" + e.code.toLowerCase(),
                      "title",
                      e.code,
                      "status",
                      e.status,
                      "code",
                      e.code,
                      "detail",
                      e.getMessage(),
                      "instance",
                      req.getRequestURI())));
      return;
    }
    try {
      chain.doFilter(req, res);
    } finally {
      SecurityContextHolder.clearContext();
    }
  }
}
