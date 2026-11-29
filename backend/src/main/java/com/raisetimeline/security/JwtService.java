package com.raisetimeline.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * アクセストークン（JWT・HS256）の発行と検証. subject に users.id を入れる.
 */
@Service
public class JwtService {

  private static final int MIN_SECRET_BYTES = 32;

  private final SecretKey key;
  private final Duration expiration;
  private final Clock clock;
  private final JwtParser parser;

  @Autowired
  public JwtService(JwtProperties properties) {
    this(properties, Clock.systemUTC());
  }

  JwtService(JwtProperties properties, Clock clock) {
    String secret = properties.secret();
    if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
      throw new IllegalStateException(
          "JWT_SECRET が未設定か短すぎます（32 バイト以上が必要）。"
              + ".env に openssl rand -base64 48 の結果を設定してください");
    }
    this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    this.expiration = properties.accessExpiration();
    this.clock = clock;
    this.parser = Jwts.parser()
        .verifyWith(key)
        .clock(() -> Date.from(clock.instant()))
        .build();
  }

  /** ユーザー ID を subject にしたトークンを発行する. */
  public String issue(long userId) {
    Instant now = clock.instant();
    return Jwts.builder()
        .subject(Long.toString(userId))
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(expiration)))
        .signWith(key, Jwts.SIG.HS256)
        .compact();
  }

  /**
   * トークンを検証してユーザー ID を返す.
   *
   * @return 期限切れ・改ざん・形式不正のときは空
   */
  public Optional<Long> parseUserId(String token) {
    try {
      String subject = parser.parseSignedClaims(token).getPayload().getSubject();
      return Optional.of(Long.parseLong(subject));
    } catch (JwtException | IllegalArgumentException e) {
      // NumberFormatException も IllegalArgumentException に含まれる
      return Optional.empty();
    }
  }
}
