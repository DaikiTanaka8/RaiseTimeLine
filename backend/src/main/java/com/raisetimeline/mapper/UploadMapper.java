package com.raisetimeline.mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * uploads テーブル（アップロードされた画像の記録. F12）へのアクセス. SQL は resources/mapper/UploadMapper.xml に書く.
 */
@Mapper
public interface UploadMapper {

  /** アップロードを記録する. purpose は post / avatar. */
  int insert(
      @Param("imageKey") String imageKey,
      @Param("userId") long userId,
      @Param("purpose") String purpose);

  /**
   * keys のうち、userId が purpose=post でアップロードし、まだどの投稿にも使っていないものの件数.
   * 指定した件数と一致すれば、すべて投稿に使える.
   */
  int countAttachablePostImages(
      @Param("userId") long userId, @Param("keys") Collection<String> keys);

  /** userId が purpose=avatar でアップロードした画像か. */
  boolean existsAvatar(@Param("userId") long userId, @Param("key") String key);

  /** 記録を削除する. S3 から削除する画像に使う. */
  int deleteByKeys(@Param("keys") Collection<String> keys);

  /** before より前にアップロードされ、投稿にもアイコンにも使われていない画像（孤児画像）のキー. 古い順. */
  List<String> findOrphanKeys(
      @Param("before") LocalDateTime before, @Param("limit") int limit);

  /** 孤児画像なら記録を削除する（1 件削除できたら 1）. 判定と削除の間に使われた画像は消さない. */
  int deleteIfOrphan(@Param("key") String key);
}
