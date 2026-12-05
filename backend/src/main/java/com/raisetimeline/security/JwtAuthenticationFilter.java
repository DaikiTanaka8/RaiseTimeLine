package com.raisetimeline.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.raisetimeline.logging.LogFields;
import java.io.IOException;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

/**
 * ログイン Cookie の JWT を検証し、有効なら AuthUser をログイン状態として設定する.
 *
 * <p>トークンがない・無効なときは何もしない（保護された API なら入口で 401 になる）.
 *
 * <p>ログイン中のユーザー ID は、リクエストの間に出るログに付くよう MDC に入れ（終わったら消す）、
 * アクセスログ（RequestLoggingFilter）でも使えるようリクエスト属性にも入れる（docs/ログ設計.md）.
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
        request.setAttribute(LogFields.USER_ID, userId);
        MDC.put(LogFields.USER_ID, String.valueOf(userId));
      });
    }
    try {
      chain.doFilter(request, response);
    } finally {
      MDC.remove(LogFields.USER_ID);
    }
  }
}
