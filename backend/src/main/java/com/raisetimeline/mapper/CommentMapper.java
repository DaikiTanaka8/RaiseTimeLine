package com.raisetimeline.mapper;

import com.raisetimeline.entity.Comment;
import com.raisetimeline.entity.CommentWithAuthor;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * comments テーブルへのアクセス. SQL は resources/mapper/CommentMapper.xml に書く.
 */
@Mapper
public interface CommentMapper {

  /** 登録後、自動採番された id を comment に設定する. 日時は DB の既定値. */
  int insert(Comment comment);

  /** 本人確認用. */
  Optional<Comment> findById(long id);

  Optional<CommentWithAuthor> findByIdWithAuthor(long id);

  /**
   * 投稿のコメントを古い順（created_at 昇順、同時刻は id 昇順）に取得する.
   *
   * @param cursorCreatedAt この位置より新しいコメントを取得する. null なら先頭から
   * @param limit 取得する最大件数
   */
  List<CommentWithAuthor> findByPostId(
      @Param("postId") long postId,
      @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
      @Param("cursorId") Long cursorId,
      @Param("limit") int limit);

  /** 本文を変更し、updated_at を現在時刻（UTC）にする（R08）. */
  int updateBody(@Param("id") long id, @Param("body") String body);

  int delete(long id);
}
