package com.raisetimeline.mapper;

import com.raisetimeline.entity.Post;
import com.raisetimeline.entity.PostImage;
import com.raisetimeline.entity.PostWithAuthor;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * posts テーブルへのアクセス. SQL は resources/mapper/PostMapper.xml に書く.
 *
 * <p>位置（カーソル）は (created_at, id) の組で表す. 日時は UTC.
 */
@Mapper
public interface PostMapper {

  /** 登録後、自動採番された id を post に設定する. 日時は DB の既定値. */
  int insert(Post post);

  /**
   * 投稿 1 件. いいね数・コメント数と、viewerId のユーザーがいいね済みかも取得する.
   */
  Optional<PostWithAuthor> findByIdWithAuthor(@Param("id") long id, @Param("viewerId") long viewerId);

  boolean existsById(long id);

  /** 本人確認用. */
  Optional<Post> findById(long id);

  /** 本文を変更し、updated_at を現在時刻（UTC）にする（R08）. */
  int updateBody(@Param("id") long id, @Param("body") String body);

  /** 投稿を削除する. コメント・いいねは外部キーの ON DELETE CASCADE で削除される（R09）. */
  int delete(long id);

  /**
   * タイムラインを新しい順（created_at 降順、同時刻は id 降順）に取得する.
   *
   * @param following true なら自分とフォロー中ユーザーの投稿だけ（R11）
   * @param cursorCreatedAt この位置より古い投稿を取得する. null なら先頭から
   * @param limit 取得する最大件数
   */
  List<PostWithAuthor> findTimeline(
      @Param("viewerId") long viewerId,
      @Param("following") boolean following,
      @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
      @Param("cursorId") Long cursorId,
      @Param("limit") int limit);

  /**
   * そのユーザーの投稿を新しい順に取得する（F03 プロフィール）. 並び順・カーソルは findTimeline と同じ.
   */
  List<PostWithAuthor> findByUserId(
      @Param("userId") long userId,
      @Param("viewerId") long viewerId,
      @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
      @Param("cursorId") Long cursorId,
      @Param("limit") int limit);

  /**
   * 指定位置より新しい、自分以外の投稿の件数を数える. max 件で数えるのをやめる.
   *
   * @param sinceCreatedAt null なら全件が対象
   */
  int countNewer(
      @Param("viewerId") long viewerId,
      @Param("following") boolean following,
      @Param("sinceCreatedAt") LocalDateTime sinceCreatedAt,
      @Param("sinceId") Long sinceId,
      @Param("max") int max);

  /**
   * 添付画像を登録する（F05）. sort_order は keys の順（0 から）.
   *
   * @param keys 1〜4 件
   */
  int insertImages(@Param("postId") long postId, @Param("keys") List<String> keys);

  /** 複数の投稿の添付画像を 1 回で取得する（N+1 対策）. 投稿 ID・表示順に並べる. */
  List<PostImage> findImagesByPostIds(@Param("postIds") Collection<Long> postIds);

  /** 投稿の添付画像のキー（表示順）. 削除時に S3 から消すために使う. */
  List<String> findImageKeys(long postId);

  /** 投稿の添付画像の枚数. */
  int countImages(long postId);
}
