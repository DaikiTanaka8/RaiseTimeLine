package com.raisetimeline.service;

import com.raisetimeline.dto.LoginRequest;
import com.raisetimeline.dto.SignupRequest;
import com.raisetimeline.entity.User;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.ConflictException;
import com.raisetimeline.exception.InvalidCredentialsException;
import com.raisetimeline.exception.UnauthenticatedException;
import com.raisetimeline.mapper.UserMapper;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ユーザー登録（F01）・ログイン（F02）.
 *
 * <p>成功したらリフレッシュトークンも同じトランザクションで発行する
 * （発行に失敗したときにユーザーだけが登録されて残らないように）.
 */
@Service
public class AuthService {

  /** BCrypt が扱える最大のバイト数. */
  private static final int BCRYPT_MAX_BYTES = 72;
  /**
   * 登録できない handle（小文字）. API のパス（GET /users/search・/users/me）と重なるため.
   * 大文字小文字を区別せずに比較する.
   */
  static final Set<String> RESERVED_HANDLES = Set.of("search", "me");

  private final UserMapper userMapper;
  private final PasswordEncoder passwordEncoder;
  private final RefreshTokenService refreshTokenService;
  /** メール未登録時にも照合を行い、応答時間からメールの存在が分からないようにするためのハッシュ. */
  private final String dummyPasswordHash;

  /** コンストラクタ. */
  public AuthService(
      UserMapper userMapper,
      PasswordEncoder passwordEncoder,
      RefreshTokenService refreshTokenService) {
    this.userMapper = userMapper;
    this.passwordEncoder = passwordEncoder;
    this.refreshTokenService = refreshTokenService;
    this.dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing-1");
  }

  /**
   * 新規登録する. 重複は事前に確認し、同時登録で INSERT が UNIQUE 制約に違反した場合も 409 にする.
   *
   * @throws BadRequestException handle が予約語
   * @throws ConflictException メールアドレスまたは handle が使用済み
   */
  @Transactional
  public LoginResult signup(SignupRequest request) {
    if (RESERVED_HANDLES.contains(request.handle().toLowerCase(Locale.ROOT))) {
      throw BadRequestException.field("handle", "このIDは使用できません");
    }
    ConflictException conflict = ConflictException.ofDuplicates(
        userMapper.existsByEmail(request.email()),
        userMapper.existsByHandleIgnoreCase(request.handle()));
    if (conflict != null) {
      throw conflict;
    }

    User user = new User();
    user.setEmail(request.email());
    user.setPasswordHash(passwordEncoder.encode(request.password()));
    user.setHandle(request.handle());
    user.setDisplayName(request.displayName());
    try {
      userMapper.insert(user);
    } catch (DuplicateKeyException e) {
      ConflictException fromDb = ConflictException.fromDuplicateKey(e);
      if (fromDb == null) {
        throw e;
      }
      throw fromDb;
    }
    return new LoginResult(user, refreshTokenService.issue(user.getId()));
  }

  /**
   * メールアドレスとパスワードで照合する.
   *
   * @throws InvalidCredentialsException メール未登録・パスワード違い（区別しない）
   */
  @Transactional
  public LoginResult login(LoginRequest request) {
    if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
      // 登録時に 72 バイト以内に制限しているので、これを超えるパスワードは一致しえない
      throw new InvalidCredentialsException();
    }
    Optional<User> user = userMapper.findByEmail(request.email());
    String hash = user.map(User::getPasswordHash).orElse(dummyPasswordHash);
    boolean matches = passwordEncoder.matches(request.password(), hash);
    if (user.isEmpty() || !matches) {
      throw new InvalidCredentialsException();
    }
    return new LoginResult(user.get(), refreshTokenService.issue(user.get().getId()));
  }

  /**
   * ログイン中のユーザーを取得する.
   *
   * @throws UnauthenticatedException トークンのユーザーが存在しない
   */
  @Transactional(readOnly = true)
  public User getCurrentUser(long userId) {
    return userMapper.findById(userId).orElseThrow(UnauthenticatedException::new);
  }
}
