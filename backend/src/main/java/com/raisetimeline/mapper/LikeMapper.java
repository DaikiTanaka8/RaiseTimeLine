package com.raisetimeline.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * likes テーブルへのアクセス. SQL は resources/mapper/LikeMapper.xml に書く.
 */
@Mapper
public interface LikeMapper {

  /** いいねを登録する. すでにあれば何もしない（冪等）. */
  void insert(@Param("userId") long userId, @Param("postId") long postId);

  /** いいねを外す. なければ何もしない（冪等）. */
  void delete(@Param("userId") long userId, @Param("postId") long postId);

  /** 全ユーザー分のいいね数. */
  long countByPostId(long postId);
}
