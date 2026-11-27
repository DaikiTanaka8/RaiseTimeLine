package com.raisetimeline.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.raisetimeline.IntegrationTestBase;
import com.raisetimeline.entity.User;
import com.raisetimeline.exception.ConflictException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** 事前チェックをすり抜けた同時登録でも、DB の制約で重複を防げることを確認する. */
class UserMapperTest extends IntegrationTestBase {

  @Autowired
  private UserMapper userMapper;

  @Test
  void 登録すると採番されたIDが設定され_UTCの作成日時が入る() {
    User user = newUser("taro@example.com", "Taro");
    userMapper.insert(user);

    assertThat(user.getId()).isNotNull();
    User found = userMapper.findById(user.getId()).orElseThrow();
    assertThat(found.getHandle()).isEqualTo("Taro");
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(userMapper.findByEmail("taro@example.com")).isPresent();
    assertThat(userMapper.existsByHandleIgnoreCase("tArO")).isTrue();
    assertThat(userMapper.existsByEmail("nobody@example.com")).isFalse();
  }

  @Test
  void 同じemailを直接INSERTするとUNIQUE制約違反になり_EMAIL_TAKENに変換できる() {
    userMapper.insert(newUser("taro@example.com", "taro"));

    DuplicateKeyException e = catchThrowableOfType(DuplicateKeyException.class,
        () -> userMapper.insert(newUser("taro@example.com", "jiro")));

    assertThat(ConflictException.fromDuplicateKey(e).getCode()).isEqualTo("EMAIL_TAKEN");
  }

  @Test
  void 大文字小文字だけ違うhandleを直接INSERTするとUNIQUE制約違反になり_HANDLE_TAKENに変換できる() {
    userMapper.insert(newUser("taro@example.com", "Taro"));

    DuplicateKeyException e = catchThrowableOfType(DuplicateKeyException.class,
        () -> userMapper.insert(newUser("other@example.com", "taro")));

    assertThat(ConflictException.fromDuplicateKey(e).getCode()).isEqualTo("HANDLE_TAKEN");
  }

  @Test
  void 大文字を含むemailや不正なhandleはDBのCHECK制約でも拒否される() {
    assertThat(catchThrowableOfType(DataIntegrityViolationException.class,
        () -> userMapper.insert(newUser("Taro@example.com", "taro")))).isNotNull();
    assertThat(catchThrowableOfType(DataIntegrityViolationException.class,
        () -> userMapper.insert(newUser("taro@example.com", "ta-ro")))).isNotNull();
  }

  private static User newUser(String email, String handle) {
    User user = new User();
    user.setEmail(email);
    user.setPasswordHash("$2a$10$dummydummydummydummydummydummydummydummydummydummydu");
    user.setHandle(handle);
    user.setDisplayName("表示名");
    return user;
  }
}
