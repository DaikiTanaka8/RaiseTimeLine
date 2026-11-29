package com.raisetimeline.mapper;

import java.time.LocalDateTime;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * refresh_tokens テーブルへのアクセス. SQL は resources/mapper/RefreshTokenMapper.xml に書く.
 *
 * <p>トークンは生の値ではなく SHA-256 ハッシュ（16 進 64 文字）で扱う. 日時は UTC.
 */
@Mapper
public interface RefreshTokenMapper {

  int insert(
      @Param("userId") long userId,
      @Param("tokenHash") String tokenHash,
      @Param("expiresAt") LocalDateTime expiresAt);

  /**
   * 有効期限内のトークンを削除し、その持ち主の users.id を返す. 1 つのトークンは 1 回しか使えない.
   *
   * @return 見つからない・期限切れなら空
   */
  Optional<Long> deleteValidReturningUserId(
      @Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);

  int deleteByTokenHash(@Param("tokenHash") String tokenHash);

  int deleteExpiredByUserId(@Param("userId") long userId, @Param("now") LocalDateTime now);
}
