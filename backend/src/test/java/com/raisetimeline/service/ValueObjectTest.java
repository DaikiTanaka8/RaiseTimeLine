package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.raisetimeline.dto.CommentRequest;
import com.raisetimeline.dto.CreatePostRequest;
import com.raisetimeline.dto.LoginRequest;
import com.raisetimeline.dto.SignupRequest;
import com.raisetimeline.dto.UpdatePostRequest;
import com.raisetimeline.dto.UpdateProfileRequest;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.ConflictException;
import com.raisetimeline.exception.ImageException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;

/**
 * 値の変換・正規化の単体テスト（同値分割）. タブ・画像の用途の変換、リクエストの正規化（前後の空白・改行コード）、重複エラーの変換.
 */
class ValueObjectTest {

  @Nested
  class タイムラインのタブ {

    @Test
    void allとfollowingだけを受け付ける() {
      assertThat(TimelineTab.parse("all")).isEqualTo(TimelineTab.ALL);
      assertThat(TimelineTab.parse("following")).isEqualTo(TimelineTab.FOLLOWING);
      assertThat(TimelineTab.ALL.isFollowing()).isFalse();
      assertThat(TimelineTab.FOLLOWING.isFollowing()).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "ALL", "Following", "mine"})
    void それ以外は400(String value) {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> TimelineTab.parse(value));

      assertThat(e.getCode()).isEqualTo("INVALID_PARAMETER");
    }
  }

  @Nested
  class 画像の用途 {

    @Test
    void postとavatarだけを受け付ける() {
      assertThat(ImagePurpose.parse("post")).isEqualTo(ImagePurpose.POST);
      assertThat(ImagePurpose.parse("avatar")).isEqualTo(ImagePurpose.AVATAR);
      assertThat(ImagePurpose.POST.value()).isEqualTo("post");
      assertThat(ImagePurpose.AVATAR.value()).isEqualTo("avatar");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "Post", "banner"})
    void それ以外は400(String value) {
      ImageException e = catchThrowableOfType(ImageException.class,
          () -> ImagePurpose.parse(value));

      assertThat(e.getCode()).isEqualTo("INVALID_IMAGE_PURPOSE");
    }
  }

  @Nested
  class リクエストの正規化 {

    @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
    @CsvSource(delimiter = '|', value = {
        "'  本文  '     | 本文",
        "'a\r\nb'       | 'a\nb'",
        "'a\rb'         | 'a\nb'",
        "'\n\n本文\n\n' | 本文",
        "'　本文　'     | 本文"})
    void 本文は改行をLFにそろえ前後の空白を除く(String input, String expected) {
      assertThat(new CreatePostRequest(input, null).body()).isEqualTo(expected);
      assertThat(new UpdatePostRequest(input).body()).isEqualTo(expected);
      assertThat(new CommentRequest(input).body()).isEqualTo(expected);
    }

    @Test
    void 未指定の本文は空文字_画像は空リスト() {
      CreatePostRequest request = new CreatePostRequest(null, null);

      assertThat(request.body()).isEmpty();
      assertThat(request.imageKeys()).isEmpty();
      assertThat(new UpdatePostRequest(null).body()).isEmpty();
      assertThat(new CommentRequest(null).body()).isEmpty();
    }

    @Test
    void プロフィールの表示名と自己紹介も正規化し_既定に戻すはtrueのときだけ() {
      UpdateProfileRequest request = new UpdateProfileRequest(" 名前 ", null, null, null);

      assertThat(request.displayName()).isEqualTo("名前");
      assertThat(request.bio()).isEmpty();
      assertThat(request.shouldRemoveAvatar()).isFalse();
      assertThat(new UpdateProfileRequest("a", "b", null, false).shouldRemoveAvatar()).isFalse();
      assertThat(new UpdateProfileRequest("a", "b", null, true).shouldRemoveAvatar()).isTrue();
    }

    @Test
    void メールアドレスは前後の空白を除いて小文字にする() {
      assertThat(new SignupRequest(" Taro@Example.COM ", "p", "h", " 名前 ").email())
          .isEqualTo("taro@example.com");
      assertThat(new SignupRequest(" Taro@Example.COM ", "p", "h", " 名前 ").displayName())
          .isEqualTo("名前");
      assertThat(new LoginRequest(" Taro@Example.COM ", "p").email())
          .isEqualTo("taro@example.com");
      assertThat(new LoginRequest(null, "p").email()).isNull();
      assertThat(new SignupRequest(null, "p", "h", null).displayName()).isNull();
    }
  }

  @Nested
  class 重複エラー {

    @Test
    void 重複がなければnull() {
      assertThat(ConflictException.ofDuplicates(false, false)).isNull();
    }

    @Test
    void 制約名から重複した項目を判定し_users以外の制約ならnull() {
      assertThat(ConflictException.fromDuplicateKey(
          new DuplicateKeyException("uq_users_email")).getCode()).isEqualTo("EMAIL_TAKEN");
      assertThat(ConflictException.fromDuplicateKey(
          new DuplicateKeyException("uq_users_handle_lower")).getCode()).isEqualTo("HANDLE_TAKEN");
      assertThat(ConflictException.fromDuplicateKey(new DuplicateKeyException("other"))).isNull();
      assertThat(ConflictException.fromDuplicateKey(new DuplicateKeyException(null))).isNull();
    }
  }
}
