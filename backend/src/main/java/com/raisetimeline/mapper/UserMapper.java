package com.raisetimeline.mapper;

import com.raisetimeline.entity.User;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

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
}
