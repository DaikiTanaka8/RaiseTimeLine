package com.raisetimeline.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT とログイン Cookie の設定（application.properties の app.jwt.*）.
 *
 * @param secret 署名鍵. 32 バイト以上. .env または環境変数 JWT_SECRET で渡す
 * @param expiration トークンと Cookie の有効期間
 * @param cookieName Cookie 名
 * @param cookieSecure Cookie に Secure 属性を付けるか（本番の HTTPS では true）
 */
@ConfigurationProperties("app.jwt")
public record JwtProperties(
    String secret, Duration expiration, String cookieName, boolean cookieSecure) {
}
