package com.raisetimeline.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 新規登録・ログインの入力検証（F01・F02. Bean Validation）の単体テスト. 境界値分析と同値分割で各項目を確かめる.
 *
 * <pre>
 * | 項目        | 有効                                   | 無効                                        |
 * |-------------|----------------------------------------|---------------------------------------------|
 * | email       | 形式が正しい・254 文字                  | 空・形式違い・255 文字                       |
 * | password    | 8〜72 文字の半角英数記号・英字と数字を含む | 7 文字・73 文字・英字なし・数字なし・全角・空白 |
 * | handle      | 3〜15 文字の英数字と _                   | 2 文字・16 文字・記号・全角                   |
 * | displayName | 1〜30 文字（前後の空白を除く・絵文字も 1 文字） | 空・空白のみ・31 文字                    |
 * </pre>
 */
class SignupRequestValidationTest {

  private static ValidatorFactory factory;
  private static Validator validator;

  @BeforeAll
  static void setUpValidator() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void closeFactory() {
    factory.close();
  }

  @Test
  void すべて正しければエラーなし() {
    assertThat(invalidFields(valid())).isEmpty();
  }

  @Test
  void メールアドレスは254文字まで_255文字はエラー() {
    String ok = emailOfLength(254);
    String ng = emailOfLength(255);

    assertThat(ok).hasSize(254);
    assertThat(ng).hasSize(255);
    assertThat(invalidFields(new SignupRequest(ok, "password1", "taro", "太郎"))).isEmpty();
    assertThat(invalidFields(new SignupRequest(ng, "password1", "taro", "太郎")))
        .containsExactly("email");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "taro", "taro@", "@example.com", "taro example@example.com"})
  void メールアドレスの形式が正しくなければエラー(String email) {
    assertThat(invalidFields(new SignupRequest(email, "password1", "taro", "太郎")))
        .containsExactly("email");
  }

  @ParameterizedTest(name = "\"{0}\"（{1}）")
  @CsvSource({
      "pass1234, 8 文字",
      "'a1!\"#$%&''()*+,-./:;<=>?@[\\]^_`{|}~', 記号すべて",
      "Password1, 大文字"})
  void パスワードは8文字以上で英字と数字を含む半角英数記号なら有効(String password, String label) {
    assertThat(invalidFields(new SignupRequest("taro@example.com", password, "taro", "太郎")))
        .as(label).isEmpty();
  }

  @Test
  void パスワードは72文字まで_73文字はエラー() {
    assertThat(invalidFields(signupWithPassword("a1" + "x".repeat(70)))).isEmpty();
    assertThat(invalidFields(signupWithPassword("a1" + "x".repeat(71))))
        .containsExactly("password");
  }

  @ParameterizedTest(name = "\"{0}\"（{1}）")
  @CsvSource({
      "pass123, 7 文字",
      "password, 数字なし",
      "12345678, 英字なし",
      "'pass 1234', 空白を含む",
      "ｐａｓｓ1234, 全角英字",
      "パスワード1234, 全角文字"})
  void パスワードの条件を満たさなければエラー(String password, String label) {
    assertThat(invalidFields(signupWithPassword(password))).as(label).containsExactly("password");
  }

  @ParameterizedTest(name = "\"{0}\"")
  @ValueSource(strings = {"abc", "abcdefghijklmno", "A_1", "___", "123"})
  void handleは3文字から15文字の英数字とアンダースコアなら有効(String handle) {
    assertThat(invalidFields(new SignupRequest("taro@example.com", "password1", handle, "太郎")))
        .isEmpty();
  }

  @ParameterizedTest(name = "\"{0}\"")
  @NullAndEmptySource
  @ValueSource(strings = {"ab", "abcdefghijklmnop", "ta-ro", "ta.ro", "たろう", "ta ro"})
  void handleの条件を満たさなければエラー(String handle) {
    assertThat(invalidFields(new SignupRequest("taro@example.com", "password1", handle, "太郎")))
        .containsExactly("handle");
  }

  @Test
  void 表示名は前後の空白を除いて1文字から30文字() {
    assertThat(invalidFields(signupWithDisplayName("  太  "))).isEmpty();
    assertThat(invalidFields(signupWithDisplayName("あ".repeat(30)))).isEmpty();
    assertThat(invalidFields(signupWithDisplayName(" " + "あ".repeat(30) + " "))).isEmpty();
    assertThat(invalidFields(signupWithDisplayName("あ".repeat(31))))
        .containsExactly("displayName");
  }

  @Test
  void 表示名は絵文字も1文字と数え_30文字まで_31文字はエラー() {
    assertThat(invalidFields(signupWithDisplayName("😀".repeat(30)))).isEmpty();
    assertThat(invalidFields(signupWithDisplayName("あ".repeat(29) + "😀"))).isEmpty();
    assertThat(invalidFields(signupWithDisplayName("😀".repeat(31))))
        .containsExactly("displayName");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "　"})
  void 表示名が空ならエラー(String displayName) {
    assertThat(invalidFields(signupWithDisplayName(displayName))).containsExactly("displayName");
  }

  @Test
  void ログインはメールアドレスとパスワードが空でなければよい() {
    assertThat(validator.validate(new LoginRequest("a", "b"))).isEmpty();
    assertThat(validator.validate(new LoginRequest("", " ")))
        .extracting(v -> v.getPropertyPath().toString())
        .containsExactlyInAnyOrder("email", "password");
  }

  /**
   * 指定した長さのメールアドレス. 形式の上限（ローカル部 64 文字・ドメインの各ラベル 63 文字）は守り、
   * 長さの上限（254 文字）だけを確かめられるようにする.
   */
  private static String emailOfLength(int length) {
    String prefix = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + ".";
    String suffix = ".com";
    return prefix + "d".repeat(length - prefix.length() - suffix.length()) + suffix;
  }

  private static SignupRequest valid() {
    return new SignupRequest("taro@example.com", "password1", "taro", "太郎");
  }

  private static SignupRequest signupWithPassword(String password) {
    return new SignupRequest("taro@example.com", password, "taro", "太郎");
  }

  private static SignupRequest signupWithDisplayName(String displayName) {
    return new SignupRequest("taro@example.com", "password1", "taro", displayName);
  }

  /** エラーになった項目名（重複なし）. */
  private static Set<String> invalidFields(SignupRequest request) {
    Set<ConstraintViolation<SignupRequest>> violations = validator.validate(request);
    return violations.stream()
        .map(v -> v.getPropertyPath().toString())
        .collect(Collectors.toSet());
  }
}
