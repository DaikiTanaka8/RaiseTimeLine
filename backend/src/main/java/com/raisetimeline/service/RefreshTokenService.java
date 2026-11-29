package com.raisetimeline.service;

import com.raisetimeline.mapper.RefreshTokenMapper;
import com.raisetimeline.security.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * リフレッシュトークン（F02）の発行・ローテーション・失効.
 *
 * <p>トークンは推測できないランダム値（32 バイト・Base64URL）. DB には SHA-256 ハッシュだけを保存するので、
 * DB の中身が漏れても生のトークンは分からない.
 */
@Service
public class RefreshTokenService {

  private static final int TOKEN_BYTES = 32;

  private final RefreshTokenMapper mapper;
  private final Duration expiration;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  /** 再発行の結果. */
  public record Rotation(long userId, String refreshToken) {
  }

  @Autowired
  public RefreshTokenService(RefreshTokenMapper mapper, JwtProperties properties) {
    this(mapper, properties, Clock.systemUTC());
  }

  RefreshTokenService(RefreshTokenMapper mapper, JwtProperties properties, Clock clock) {
    this.mapper = mapper;
    this.expiration = properties.refreshExpiration();
    this.clock = clock;
  }

  /**
   * 新しいリフレッシュトークンを発行する. ついでにそのユーザーの期限切れトークンを削除する.
   *
   * @return Cookie に入れる生のトークン
   */
  @Transactional
  public String issue(long userId) {
    Instant now = clock.instant();
    mapper.deleteExpiredByUserId(userId, toUtc(now));
    return insertNew(userId, now);
  }

  /**
   * トークンを使って新しいトークンに入れ替える（ローテーション）. 古いトークンは削除され二度と使えない.
   *
   * @return トークンがない・不正・期限切れ・使用済みなら空
   */
  @Transactional
  public Optional<Rotation> rotate(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      return Optional.empty();
    }
    Instant now = clock.instant();
    return mapper.deleteValidReturningUserId(hash(rawToken), toUtc(now))
        .map(userId -> new Rotation(userId, insertNew(userId, now)));
  }

  /** トークンを失効させる（ログアウト）. 存在しなくてもエラーにしない. */
  @Transactional
  public void revoke(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      return;
    }
    mapper.deleteByTokenHash(hash(rawToken));
  }

  private String insertNew(long userId, Instant now) {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    mapper.insert(userId, hash(token), toUtc(now.plus(expiration)));
    return token;
  }

  /** SHA-256 の 16 進表記（64 文字）. */
  static String hash(String rawToken) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(rawToken.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      // SHA-256 はすべての Java 実行環境で必ず使える
      throw new IllegalStateException(e);
    }
  }

  private static LocalDateTime toUtc(Instant instant) {
    return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
