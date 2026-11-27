package com.raisetimeline.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

/**
 * ログイン Cookie の JWT を検証し、有効なら AuthUser をログイン状態として設定する.
 *
 * <p>トークンがない・無効なときは何もしない（保護された API なら入口で 401 になる）.
 * サーブレットフィルターとして二重登録されないよう、Bean にはせず SecurityConfig で生成する.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final JwtService jwtService;
  private final String cookieName;

  public JwtAuthenticationFilter(JwtService jwtService, String cookieName) {
    this.jwtService = jwtService;
    this.cookieName = cookieName;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Cookie cookie = WebUtils.getCookie(request, cookieName);
    if (cookie != null && !cookie.getValue().isEmpty()) {
      jwtService.parseUserId(cookie.getValue()).ifPresent(userId -> {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
            new AuthUser(userId), null, List.of());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
      });
    }
    chain.doFilter(request, response);
  }
}
