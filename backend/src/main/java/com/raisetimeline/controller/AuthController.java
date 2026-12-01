package com.raisetimeline.controller;

import com.raisetimeline.config.ApiErrorResponse;
import com.raisetimeline.config.OpenApiConfig;
import com.raisetimeline.dto.ErrorResponse;
import com.raisetimeline.dto.LoginRequest;
import com.raisetimeline.dto.MeResponse;
import com.raisetimeline.dto.SignupRequest;
import com.raisetimeline.security.AuthCookieService;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.security.JwtService;
import com.raisetimeline.entity.User;
import com.raisetimeline.service.AuthService;
import com.raisetimeline.service.ImageStorage;
import com.raisetimeline.service.LoginResult;
import com.raisetimeline.service.RefreshTokenService;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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
 * 認証 API（F01 ユーザー登録・F02 ログイン／再発行／ログアウト）.
 *
 * <p>ログインに成功するとアクセストークン（JWT）とリフレッシュトークンの 2 つの Cookie を発行する.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = OpenApiConfig.TAG_AUTH)
public class AuthController {

  /** ログイン Cookie の説明（API 仕様書用）. */
  private static final String LOGIN_COOKIES = "access_token（JWT・15 分・Path=/）と"
      + "refresh_token（7 日・Path=/api/auth）. どちらも HttpOnly";

  private final AuthService authService;
  private final JwtService jwtService;
  private final RefreshTokenService refreshTokenService;
  private final AuthCookieService authCookieService;
  private final ImageStorage imageStorage;

  /** コンストラクタ. */
  public AuthController(
      AuthService authService,
      JwtService jwtService,
      RefreshTokenService refreshTokenService,
      AuthCookieService authCookieService,
      ImageStorage imageStorage) {
    this.authService = authService;
    this.jwtService = jwtService;
    this.refreshTokenService = refreshTokenService;
    this.authCookieService = authCookieService;
    this.imageStorage = imageStorage;
  }

  /** 新規登録. 成功したらそのままログイン状態にする. */
  @SecurityRequirements
  @ApiResponse(responseCode = "201", description = "登録成功. ログイン Cookie を発行する",
      headers = @Header(name = HttpHeaders.SET_COOKIE, description = LOGIN_COOKIES))
  @ApiErrorResponse(status = 400, description = "handle が予約語（search・me）")
  @ApiErrorResponse(status = 409, description = "メールアドレスまたは handle が登録済み")
  @PostMapping(path = "/signup", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<MeResponse> signup(@Valid @RequestBody SignupRequest request) {
    return loginResponse(ResponseEntity.status(HttpStatus.CREATED), authService.signup(request));
  }

  /** ログイン. */
  @SecurityRequirements
  @ApiResponse(responseCode = "200", description = "ログイン成功. ログイン Cookie を発行する",
      headers = @Header(name = HttpHeaders.SET_COOKIE, description = LOGIN_COOKIES))
  @ApiErrorResponse(status = 401, description = "メールアドレスまたはパスワードが違う")
  @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<MeResponse> login(@Valid @RequestBody LoginRequest request) {
    return loginResponse(ResponseEntity.ok(), authService.login(request));
  }

  /**
   * リフレッシュトークンでアクセストークンを再発行する. リフレッシュトークンも新しいものに入れ替える.
   * 失敗したときは 401（フロントはログイン画面へ）.
   *
   * <p>失敗しても Cookie は消さない. 複数タブで同時に再発行すると、負けた側の応答が
   * 勝った側で受け取ったばかりの新しい Cookie を消してしまうため.
   *
   * <p>ログイン不要の API なので、他サイトのフォームから送られて Cookie を消されない（強制ログアウト）よう
   * JSON 限定にする（JSON の POST は他サイトからだと CORS のプリフライトで止まる）. ボディは空の {} でよい.
   */
  @SecurityRequirements
  @ApiResponse(responseCode = "204", description = "再発行成功. ログイン Cookie を作り直す",
      headers = @Header(name = HttpHeaders.SET_COOKIE, description = LOGIN_COOKIES),
      content = @Content)
  @ApiErrorResponse(status = 401,
      description = "リフレッシュトークンがない・無効・期限切れ・使用済み（ログイン画面へ）")
  @PostMapping(path = "/refresh", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ErrorResponse> refresh(HttpServletRequest request) {
    return authCookieService.readRefreshToken(request)
        .flatMap(refreshTokenService::rotate)
        .map(rotation -> withLoginCookies(
            ResponseEntity.status(HttpStatus.NO_CONTENT), rotation.userId(),
            rotation.refreshToken())
            .<ErrorResponse>build())
        .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(ErrorResponse.of("UNAUTHORIZED", "ログインしてください")));
  }

  /**
   * ログアウト. リフレッシュトークンを失効させ、両方の Cookie を消す. 未ログインでも 204（冪等）.
   * 再発行と同じ理由で JSON 限定にする. ボディは空の {} でよい.
   */
  @SecurityRequirements
  @ApiResponse(responseCode = "204", description = "ログアウト成功（未ログインでも同じ）",
      headers = @Header(name = HttpHeaders.SET_COOKIE,
          description = "access_token・refresh_token を Max-Age=0 で消す"))
  @PostMapping(path = "/logout", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<Void> logout(HttpServletRequest request) {
    authCookieService.readRefreshToken(request).ifPresent(refreshTokenService::revoke);
    return withClearedCookies(ResponseEntity.status(HttpStatus.NO_CONTENT)).build();
  }

  /** ログイン中の自分の情報. */
  @GetMapping("/me")
  public MeResponse me(@AuthenticationPrincipal AuthUser authUser) {
    return toMe(authService.getCurrentUser(authUser.id()));
  }

  private ResponseEntity<MeResponse> loginResponse(
      ResponseEntity.BodyBuilder builder, LoginResult result) {
    return withLoginCookies(builder, result.user().getId(), result.refreshToken())
        .body(toMe(result.user()));
  }

  private MeResponse toMe(User user) {
    return MeResponse.from(user, imageStorage.presignedUrl(user.getAvatarKey()));
  }

  private ResponseEntity.BodyBuilder withLoginCookies(
      ResponseEntity.BodyBuilder builder, long userId, String refreshToken) {
    return builder
        .header(HttpHeaders.SET_COOKIE,
            authCookieService.accessCookie(jwtService.issue(userId)).toString())
        .header(HttpHeaders.SET_COOKIE,
            authCookieService.refreshCookie(refreshToken).toString());
  }

  private ResponseEntity.BodyBuilder withClearedCookies(ResponseEntity.BodyBuilder builder) {
    return builder
        .header(HttpHeaders.SET_COOKIE, authCookieService.clearAccess().toString())
        .header(HttpHeaders.SET_COOKIE, authCookieService.clearRefresh().toString());
  }
}
