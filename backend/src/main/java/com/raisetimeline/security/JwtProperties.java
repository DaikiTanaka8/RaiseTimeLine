package com.raisetimeline.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ログイントークンと Cookie の設定（application.properties の app.jwt.*）.
 *
 * @param secret アクセストークン（JWT）の署名鍵. 32 バイト以上. .env または環境変数 JWT_SECRET で渡す
 * @param accessExpiration アクセストークンとその Cookie の有効期間
 * @param refreshExpiration リフレッシュトークンとその Cookie の有効期間
 * @param accessCookieName アクセストークンの Cookie 名
 * @param refreshCookieName リフレッシュトークンの Cookie 名
 * @param cookieSecure Cookie に Secure 属性を付けるか（本番の HTTPS では true）
 */
@ConfigurationProperties("app.jwt")
public record JwtProperties(
    String secret,
    Duration accessExpiration,
    Duration refreshExpiration,
    String accessCookieName,
    String refreshCookieName,
    boolean cookieSecure) {
}
