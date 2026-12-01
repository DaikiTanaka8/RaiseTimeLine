package com.raisetimeline.mapper;

import com.raisetimeline.entity.User;
import com.raisetimeline.entity.UserProfile;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * users テーブルへのアクセス. SQL は resources/mapper/UserMapper.xml に書く.
 */
@Mapper
public interface UserMapper {

  Optional<User> findById(long id);

  /** email は小文字に正規化済みの値を渡す. */
  Optional<User> findByEmail(String email);

  /** email は小文字に正規化済みの値を渡す. */
  boolean existsByEmail(String email);

  /** handle の大文字小文字を区別せずに存在を確認する. */
  boolean existsByHandleIgnoreCase(String handle);

  /** 登録後、自動採番された id を user に設定する. */
  int insert(User user);

  /**
   * プロフィール（F03）. handle の大文字小文字を区別しない. フォロー数・フォロワー数と、
   * viewerId のユーザーがフォロー済みかも取得する.
   */
  Optional<UserProfile> findProfileByHandle(
      @Param("handle") String handle, @Param("viewerId") long viewerId);

  /** プロフィール（ID 指定）. 更新後の自分の情報を返すときに使う. */
  Optional<UserProfile> findProfileById(@Param("id") long id, @Param("viewerId") long viewerId);

  /** handle（大文字小文字を区別しない）からユーザー ID を取得する. */
  Optional<Long> findIdByHandle(String handle);

  /**
   * userId がフォローしているユーザーを、フォロー日時の新しい順（同時刻はユーザー id 降順）に取得する（F14）.
   *
   * @param cursorCreatedAt この位置より古いフォローを取得する. null なら先頭から
   * @param limit 取得する最大件数
   */
  List<UserProfile> findFollowing(
      @Param("userId") long userId,
      @Param("viewerId") long viewerId,
      @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
      @Param("cursorUserId") Long cursorUserId,
      @Param("limit") int limit);

  /** userId をフォローしているユーザー（フォロワー）. 並び順・引数は findFollowing と同じ. */
  List<UserProfile> findFollowers(
      @Param("userId") long userId,
      @Param("viewerId") long viewerId,
      @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
      @Param("cursorUserId") Long cursorUserId,
      @Param("limit") int limit);

  /**
   * ユーザー検索（F15）. viewerId 自身は含めない. handle・表示名の部分一致（大文字小文字を区別しない）で、
   * 一致の強さの順位（match_rank: 0 = handle の完全一致, 1 = 前方一致, 2 = その他）、登録日時の新しい順、id の降順に並べる.
   * 検索語が null なら全員を順位 0 として登録日時の新しい順に並べる（新しく参加したユーザー）.
   *
   * @param q 正規化済みの検索語（完全一致の判定に使う）. null なら絞り込まない
   * @param containsPattern LIKE 用にエスケープ済みの {@code %q%}
   * @param prefixPattern LIKE 用にエスケープ済みの {@code q%}
   * @param cursorRank この位置より後を取得する. cursorCreatedAt が null なら先頭から
   * @param limit 取得する最大件数
   */
  List<UserProfile> search(
      @Param("viewerId") long viewerId,
      @Param("q") String q,
      @Param("containsPattern") String containsPattern,
      @Param("prefixPattern") String prefixPattern,
      @Param("cursorRank") Integer cursorRank,
      @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
      @Param("cursorId") Long cursorId,
      @Param("limit") int limit);

  /** 現在のアイコンのキー（未設定・ユーザーなしは null）. 更新が終わるまで行をロックする. */
  String findAvatarKeyForUpdate(long id);

  /**
   * 表示名・自己紹介・アイコンを更新する（F04）. updated_at も更新する.
   *
   * @param bio 未設定は null
   * @param avatarKey 新しいアイコンのキー. null ならアイコンを変更しない
   * @param removeAvatar true ならアイコンを既定に戻す（avatar_key を NULL にする）
   */
  int updateProfile(
      @Param("id") long id,
      @Param("displayName") String displayName,
      @Param("bio") String bio,
      @Param("avatarKey") String avatarKey,
      @Param("removeAvatar") boolean removeAvatar);
}
