package com.raisetimeline.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * follows テーブルへのアクセス（F13）. SQL は resources/mapper/FollowMapper.xml に書く.
 */
@Mapper
public interface FollowMapper {

  /** フォローする. すでにフォロー済みなら何もしない（冪等）. */
  int insert(@Param("followerId") long followerId, @Param("followeeId") long followeeId);

  /** フォローを解除する. 未フォローなら何もしない（冪等）. */
  int delete(@Param("followerId") long followerId, @Param("followeeId") long followeeId);

  /** そのユーザーのフォロワー数. */
  long countFollowers(long userId);
}
