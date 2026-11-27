package com.raisetimeline.controller;

import com.raisetimeline.dto.LoginRequest;
import com.raisetimeline.dto.MeResponse;
import com.raisetimeline.dto.SignupRequest;
import com.raisetimeline.entity.User;
import com.raisetimeline.security.AuthCookieService;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.security.JwtService;
import com.raisetimeline.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 認証 API（F01 ユーザー登録・F02 ログイン／ログアウト）.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;
  private final JwtService jwtService;
  private final AuthCookieService authCookieService;

  /** コンストラクタ. */
  public AuthController(
      AuthService authService, JwtService jwtService, AuthCookieService authCookieService) {
    this.authService = authService;
    this.jwtService = jwtService;
    this.authCookieService = authCookieService;
  }

  /** 新規登録. 成功したらそのままログイン状態にする. */
  @PostMapping(path = "/signup", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<MeResponse> signup(@Valid @RequestBody SignupRequest request) {
    User user = authService.signup(request);
    return withLoginCookie(ResponseEntity.status(HttpStatus.CREATED), user);
  }

  /** ログイン. */
  @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<MeResponse> login(@Valid @RequestBody LoginRequest request) {
    User user = authService.login(request);
    return withLoginCookie(ResponseEntity.ok(), user);
  }

  /** ログアウト. ログイン Cookie を消す. */
  @PostMapping("/logout")
  public ResponseEntity<Void> logout() {
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, authCookieService.clear().toString())
        .build();
  }

  /** ログイン中の自分の情報. */
  @GetMapping("/me")
  public MeResponse me(@AuthenticationPrincipal AuthUser authUser) {
    return MeResponse.from(authService.getCurrentUser(authUser.id()));
  }

  private ResponseEntity<MeResponse> withLoginCookie(
      ResponseEntity.BodyBuilder builder, User user) {
    String token = jwtService.issue(user.getId());
    return builder
        .header(HttpHeaders.SET_COOKIE, authCookieService.create(token).toString())
        .body(MeResponse.from(user));
  }
}
