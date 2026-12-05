package com.raisetimeline.service;

import static com.raisetimeline.service.Fixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.dto.LoginRequest;
import com.raisetimeline.dto.SignupRequest;
import com.raisetimeline.entity.User;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.ConflictException;
import com.raisetimeline.dto.ErrorResponse.FieldErrorItem;
import com.raisetimeline.exception.InvalidCredentialsException;
import com.raisetimeline.exception.UnauthenticatedException;
import com.raisetimeline.mapper.UserMapper;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * AuthService の単体テスト（F01・F02）. パスワードのハッシュは本物の BCrypt（テスト用に強度を下げたもの）で確かめる.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

  private static final long USER_ID = 7;

  @Mock
  private UserMapper userMapper;
  @Mock
  private RefreshTokenService refreshTokenService;

  private PasswordEncoder passwordEncoder;
  private AuthService authService;

  @BeforeEach
  void setUp() {
    passwordEncoder = spy(new BCryptPasswordEncoder(4));
    authService = new AuthService(userMapper, passwordEncoder, refreshTokenService);
  }

  @Nested
  class 新規登録 {

    @ParameterizedTest
    @ValueSource(strings = {"search", "me", "ME", "Search"})
    void 予約語のhandleは大文字小文字に関係なく400で重複確認もしない(String handle) {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> authService.signup(signup("taro@example.com", handle)));

      PostServiceTest.assertField(e, "handle", "このIDは使用できません");
      verifyNoInteractions(userMapper, refreshTokenService);
    }

    /** メール・handle の重複のデシジョンテーブル. */
    @ParameterizedTest(name = "email 重複={0}, handle 重複={1} → {2}")
    @CsvSource({
        "true,  false, EMAIL_TAKEN",
        "false, true,  HANDLE_TAKEN",
        "true,  true,  DUPLICATE"})
    void 重複があれば409で登録しない(boolean emailTaken, boolean handleTaken, String code) {
      when(userMapper.existsByEmail("taro@example.com")).thenReturn(emailTaken);
      when(userMapper.existsByHandleIgnoreCase("taro")).thenReturn(handleTaken);

      ConflictException e = catchThrowableOfType(ConflictException.class,
          () -> authService.signup(signup("taro@example.com", "taro")));

      assertThat(e.getCode()).isEqualTo(code);
      assertThat(e.getFieldErrors()).hasSize(emailTaken && handleTaken ? 2 : 1);
      verify(userMapper, never()).insert(any());
      verifyNoInteractions(refreshTokenService);
    }

    @Test
    void 重複がなければパスワードをBCryptでハッシュ化して登録し_リフレッシュトークンを発行する() {
      stubInsert();
      when(refreshTokenService.issue(USER_ID)).thenReturn("refresh");

      LoginResult result = authService.signup(
          new SignupRequest(" Taro@Example.COM ", "password1", "Taro", "  太郎  "));

      ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
      verify(userMapper).insert(captor.capture());
      User saved = captor.getValue();
      assertThat(saved.getEmail()).as("小文字に正規化").isEqualTo("taro@example.com");
      assertThat(saved.getHandle()).as("handle は入力どおり").isEqualTo("Taro");
      assertThat(saved.getDisplayName()).as("前後の空白を除く").isEqualTo("太郎");
      assertThat(saved.getPasswordHash()).isNotEqualTo("password1").startsWith("$2a$");
      assertThat(passwordEncoder.matches("password1", saved.getPasswordHash())).isTrue();
      assertThat(result.user().getId()).isEqualTo(USER_ID);
      assertThat(result.refreshToken()).isEqualTo("refresh");
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({"uq_users_email, EMAIL_TAKEN", "uq_users_handle_lower, HANDLE_TAKEN"})
    void 同時登録でINSERTが一意制約違反になったら409に変換する(String constraint, String code) {
      doThrow(new DuplicateKeyException("violates unique constraint \"" + constraint + "\""))
          .when(userMapper).insert(any());

      ConflictException e = catchThrowableOfType(ConflictException.class,
          () -> authService.signup(signup("taro@example.com", "taro")));

      assertThat(e.getCode()).isEqualTo(code);
      verifyNoInteractions(refreshTokenService);
    }

    @Test
    void users以外の一意制約違反はそのまま投げる() {
      DuplicateKeyException original = new DuplicateKeyException("uq_something_else");
      doThrow(original).when(userMapper).insert(any());

      assertThatThrownBy(() -> authService.signup(signup("taro@example.com", "taro")))
          .isSameAs(original);
    }
  }

  @Nested
  class ログイン {

    @Test
    void メールとパスワードが一致すればリフレッシュトークンを発行する() {
      User user = user(USER_ID, "taro");
      user.setPasswordHash(passwordEncoder.encode("password1"));
      when(userMapper.findByEmail("taro@example.com")).thenReturn(Optional.of(user));
      when(refreshTokenService.issue(USER_ID)).thenReturn("refresh");

      LoginResult result = authService.login(new LoginRequest("TARO@example.com", "password1"));

      assertThat(result.user()).isSameAs(user);
      assertThat(result.refreshToken()).isEqualTo("refresh");
    }

    @Test
    void パスワードが違えば401でトークンを発行しない() {
      User user = user(USER_ID, "taro");
      user.setPasswordHash(passwordEncoder.encode("password1"));
      when(userMapper.findByEmail("taro@example.com")).thenReturn(Optional.of(user));

      assertThatThrownBy(() -> authService.login(new LoginRequest("taro@example.com", "password2")))
          .isInstanceOf(InvalidCredentialsException.class)
          .hasMessage("メールアドレスまたはパスワードが違います");
      verifyNoInteractions(refreshTokenService);
    }

    @Test
    void 未登録のメールでもダミーのハッシュと照合してから同じ401にする() {
      when(userMapper.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

      assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "password1")))
          .isInstanceOf(InvalidCredentialsException.class)
          .hasMessage("メールアドレスまたはパスワードが違います");
      // 応答時間でメールの登録有無が分からないよう、未登録でも BCrypt の照合を行う
      verify(passwordEncoder).matches(eq("password1"), anyString());
      verifyNoInteractions(refreshTokenService);
    }

    @Test
    void パスワードが72バイトならDBで照合する() {
      when(userMapper.findByEmail("taro@example.com")).thenReturn(Optional.empty());

      assertThatThrownBy(() -> authService.login(new LoginRequest("taro@example.com", "a".repeat(72))))
          .isInstanceOf(InvalidCredentialsException.class);
      verify(userMapper).findByEmail("taro@example.com");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"73 バイトの英字", "25 文字の全角（75 バイト）"})
    void パスワードが72バイトを超えれば照合せずに401(String label) {
      String password = label.startsWith("73") ? "a".repeat(73) : "あ".repeat(25);

      assertThatThrownBy(() -> authService.login(new LoginRequest("taro@example.com", password)))
          .isInstanceOf(InvalidCredentialsException.class);
      verifyNoInteractions(userMapper, refreshTokenService);
    }
  }

  @Nested
  class ログイン中のユーザー {

    @Test
    void ユーザーがいれば返す() {
      User user = user(USER_ID, "taro");
      when(userMapper.findById(USER_ID)).thenReturn(Optional.of(user));

      assertThat(authService.getCurrentUser(USER_ID)).isSameAs(user);
    }

    @Test
    void トークンは有効でもユーザーが削除されていれば401() {
      when(userMapper.findById(anyLong())).thenReturn(Optional.empty());

      assertThatThrownBy(() -> authService.getCurrentUser(USER_ID))
          .isInstanceOf(UnauthenticatedException.class);
    }
  }

  @Test
  void 予約語のhandleは検索とme() {
    assertThat(AuthService.RESERVED_HANDLES).containsExactlyInAnyOrder("search", "me");
  }

  @Test
  void 重複のfieldErrorsはメールが先() {
    when(userMapper.existsByEmail(anyString())).thenReturn(true);
    when(userMapper.existsByHandleIgnoreCase(anyString())).thenReturn(true);

    ConflictException e = catchThrowableOfType(ConflictException.class,
        () -> authService.signup(signup("taro@example.com", "taro")));

    assertThat(e.getFieldErrors()).extracting(FieldErrorItem::field, FieldErrorItem::message)
        .containsExactly(
            tuple("email", "このメールアドレスは既に登録されています"),
            tuple("handle", "このIDは既に使われています"));
  }

  private void stubInsert() {
    doAnswer(invocation -> {
      invocation.<User>getArgument(0).setId(USER_ID);
      return 1;
    }).when(userMapper).insert(any());
  }

  private static SignupRequest signup(String email, String handle) {
    return new SignupRequest(email, "password1", handle, "表示名");
  }
}
