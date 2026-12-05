package com.raisetimeline.service;

import static com.raisetimeline.service.Fixtures.BASE;
import static com.raisetimeline.service.Fixtures.posts;
import static com.raisetimeline.service.Fixtures.profile;
import static com.raisetimeline.service.Fixtures.profiles;
import static com.raisetimeline.service.PostServiceTest.assertField;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.dto.PostPageResponse;
import com.raisetimeline.dto.UpdateProfileRequest;
import com.raisetimeline.dto.UserPageResponse;
import com.raisetimeline.dto.UserResponse;
import com.raisetimeline.entity.UserProfile;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.exception.UnauthenticatedException;
import com.raisetimeline.mapper.PostMapper;
import com.raisetimeline.mapper.UploadMapper;
import com.raisetimeline.mapper.UserMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * UserService の単体テスト（F03・F04・F14・F15）.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

  private static final long ALICE = 1;
  private static final long BOB = 2;

  @Mock
  private UserMapper userMapper;
  @Mock
  private PostMapper postMapper;
  @Mock
  private UploadMapper uploadMapper;
  @Mock
  private ImageStorage imageStorage;
  @Mock
  private PostResponseAssembler postAssembler;
  @InjectMocks
  private UserService userService;

  @Nested
  class プロフィール {

    @Test
    void ユーザーがいればアイコンを署名付きURLにして返し_メールアドレスは含めない() {
      UserProfile bob = profile(BOB, "bob");
      bob.setAvatarKey("avatars/2/a.png");
      bob.setFollowerCount(3);
      bob.setFollowedByMe(true);
      when(userMapper.findProfileByHandle("BOB", ALICE)).thenReturn(Optional.of(bob));
      when(imageStorage.presignedUrl("avatars/2/a.png")).thenReturn("https://signed/a.png");

      UserResponse response = userService.getProfile(ALICE, "BOB");

      assertThat(response.handle()).isEqualTo("bob");
      assertThat(response.avatarUrl()).isEqualTo("https://signed/a.png");
      assertThat(response.followerCount()).isEqualTo(3);
      assertThat(response.followedByMe()).isTrue();
      assertThat(UserResponse.class.getRecordComponents())
          .extracting(c -> c.getName()).doesNotContain("email");
    }

    @Test
    void ユーザーがいなければ404() {
      when(userMapper.findProfileByHandle("nobody", ALICE)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> userService.getProfile(ALICE, "nobody"))
          .isInstanceOf(NotFoundException.class);
    }
  }

  @Nested
  class 投稿一覧 {

    @ParameterizedTest(name = "{0} 件取得 → 次ページあり {1}")
    @CsvSource({"20, false", "21, true"})
    void ユーザーの投稿を20件ずつ返し_最新位置は返さない(int fetched, boolean hasNext) {
      when(userMapper.findIdByHandle("bob")).thenReturn(Optional.of(BOB));
      when(postMapper.findByUserId(BOB, ALICE, null, null, 21)).thenReturn(posts(fetched));
      when(postAssembler.toResponses(anyList())).thenReturn(List.of());

      PostPageResponse page = userService.getPosts(ALICE, "bob", null);

      assertThat(page.nextCursor() != null).isEqualTo(hasNext);
      assertThat(page.newestCursor()).isNull();
    }

    @Test
    void カーソルの続きから取得する() {
      when(userMapper.findIdByHandle("bob")).thenReturn(Optional.of(BOB));
      when(postMapper.findByUserId(BOB, ALICE, BASE, 9L, 21)).thenReturn(List.of());

      userService.getPosts(ALICE, "bob", new PostCursor(BASE, 9).encode());

      verify(postMapper).findByUserId(BOB, ALICE, BASE, 9L, 21);
    }

    @Test
    void ユーザーがいなければ404で投稿を検索しない() {
      when(userMapper.findIdByHandle("nobody")).thenReturn(Optional.empty());

      assertThatThrownBy(() -> userService.getPosts(ALICE, "nobody", null))
          .isInstanceOf(NotFoundException.class);
      verifyNoInteractions(postMapper);
    }
  }

  @Nested
  class フォロー一覧 {

    @Test
    void フォロー中の次ページの位置はフォロー日時とユーザーIDの組() {
      List<UserProfile> rows = profiles(21);
      when(userMapper.findIdByHandle("bob")).thenReturn(Optional.of(BOB));
      when(userMapper.findFollowing(BOB, ALICE, null, null, 21)).thenReturn(rows);

      UserPageResponse page = userService.getFollowing(ALICE, "bob", null);

      assertThat(page.items()).hasSize(20);
      UserProfile last = rows.get(19);
      assertThat(PostCursor.decode(page.nextCursor()))
          .isEqualTo(new PostCursor(last.getFollowedAt(), last.getId()));
    }

    @Test
    void フォロワーはカーソルの続きから取得し_最後のページなら次の位置はない() {
      when(userMapper.findIdByHandle("bob")).thenReturn(Optional.of(BOB));
      when(userMapper.findFollowers(BOB, ALICE, BASE, 3L, 21)).thenReturn(profiles(2));

      UserPageResponse page = userService.getFollowers(
          ALICE, "bob", new PostCursor(BASE, 3).encode());

      assertThat(page.items()).hasSize(2);
      assertThat(page.nextCursor()).isNull();
    }

    @Test
    void ユーザーがいなければ404() {
      when(userMapper.findIdByHandle("nobody")).thenReturn(Optional.empty());

      assertThatThrownBy(() -> userService.getFollowing(ALICE, "nobody", null))
          .isInstanceOf(NotFoundException.class);
      assertThatThrownBy(() -> userService.getFollowers(ALICE, "nobody", null))
          .isInstanceOf(NotFoundException.class);
    }
  }

  @Nested
  class 検索 {

    @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
    @CsvSource(delimiter = '|', value = {
        "tanaka       | tanaka",
        "'  tanaka  ' | tanaka",
        "@tanaka      | tanaka",
        "'@ tanaka'   | tanaka",
        "@@tanaka     | @tanaka",
        "ta@naka      | ta@naka",
        "@            | ''",
        "''           | ''"})
    void 検索語は前後の空白と先頭の1つのアットマークを除く(String q, String expected) {
      assertThat(UserService.normalizeSearchTerm(q)).isEqualTo(expected);
    }

    @Test
    void nullの検索語は空と同じ() {
      assertThat(UserService.normalizeSearchTerm(null)).isEmpty();
    }

    @ParameterizedTest(name = "\"{0}\" → \"{1}\"")
    @CsvSource(delimiter = '|', value = {
        "abc     | abc",
        "100%    | 100\\%",
        "a_b     | a\\_b",
        "a\\b    | a\\\\b",
        "%_\\    | \\%\\_\\\\"})
    void LIKEの特殊文字をエスケープする(String input, String expected) {
      assertThat(UserService.escapeLike(input)).isEqualTo(expected);
    }

    @Test
    void 検索語をエスケープして部分一致と前方一致のパターンを渡す() {
      when(userMapper.search(ALICE, "50%_off", "%50\\%\\_off%", "50\\%\\_off%",
          null, null, null, 21)).thenReturn(List.of());

      userService.search(ALICE, " @50%_off ", null);

      verify(userMapper).search(ALICE, "50%_off", "%50\\%\\_off%", "50\\%\\_off%",
          null, null, null, 21);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "@"})
    void 検索語が空なら絞り込まずに新しく参加したユーザーを返す(String q) {
      when(userMapper.search(eq(ALICE), isNull(), eq("%%"), eq("%"), isNull(), isNull(),
          isNull(), eq(21))).thenReturn(List.of(profile(BOB, "bob")));

      assertThat(userService.search(ALICE, q, null).items()).hasSize(1);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"a", "😀"})
    void 検索語は50文字まで_51文字なら400(String ch) {
      when(userMapper.search(anyLong(), anyString(), anyString(), anyString(), any(), any(),
          any(), anyInt())).thenReturn(List.of());

      userService.search(ALICE, ch.repeat(50), null);
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> userService.search(ALICE, ch.repeat(51), null));

      assertField(e, "q", "50文字以内で入力してください");
    }

    @Test
    void 次ページの位置は順位_登録日時_IDの組で_カーソルの続きから検索する() {
      List<UserProfile> rows = profiles(21);
      rows.forEach(user -> user.setMatchRank(1));
      when(userMapper.search(eq(ALICE), eq("user"), anyString(), anyString(), isNull(), isNull(),
          isNull(), eq(21))).thenReturn(rows);

      UserPageResponse page = userService.search(ALICE, "user", null);

      assertThat(page.items()).hasSize(20);
      UserSearchCursor next = UserSearchCursor.decode(page.nextCursor());
      assertThat(next).isEqualTo(UserSearchCursor.of(rows.get(19)));

      when(userMapper.search(eq(ALICE), eq("user"), anyString(), anyString(), eq(1),
          eq(next.createdAt()), eq(next.id()), eq(21))).thenReturn(List.of());
      assertThat(userService.search(ALICE, "user", page.nextCursor()).nextCursor()).isNull();
    }

    @Test
    void カーソルが不正なら400で検索しない() {
      assertThatThrownBy(() -> userService.search(ALICE, "a", "???"))
          .isInstanceOf(BadRequestException.class);
      verifyNoInteractions(userMapper);
    }
  }

  @Nested
  class プロフィール更新 {

    @ParameterizedTest(name = "表示名 {0} 文字")
    @ValueSource(ints = {1, 30})
    void 表示名は1文字から30文字まで_絵文字も1文字と数える(int length) {
      stubUpdated(null);

      userService.updateMe(ALICE, request("😀".repeat(length), "", null, null));

      verify(userMapper).updateProfile(ALICE, "😀".repeat(length), null, null, false);
    }

    @Test
    void 表示名が空白だけなら400() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> userService.updateMe(ALICE, request("   ", "", null, null)));

      assertField(e, "displayName", "表示名を入力してください");
      verifyNoInteractions(userMapper);
    }

    @Test
    void 表示名が31文字なら400() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> userService.updateMe(ALICE, request("あ".repeat(31), "", null, null)));

      assertField(e, "displayName", "表示名は30文字以内で入力してください");
    }

    @Test
    void 自己紹介は160文字まで_161文字なら400() {
      stubUpdated(null);
      userService.updateMe(ALICE, request("名前", "あ".repeat(160), null, null));
      verify(userMapper).updateProfile(ALICE, "名前", "あ".repeat(160), null, false);

      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> userService.updateMe(ALICE, request("名前", "あ".repeat(161), null, null)));
      assertField(e, "bio", "自己紹介は160文字以内で入力してください");
    }

    @Test
    void 空の自己紹介はNULLとして保存する() {
      stubUpdated(null);

      userService.updateMe(ALICE, request("名前", "  ", null, null));

      verify(userMapper).updateProfile(ALICE, "名前", null, null, false);
    }

    @Test
    void アイコンの指定と既定に戻すを同時に指定したら400() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> userService.updateMe(ALICE, request("名前", "", "avatars/1/new.png", true)));

      assertField(e, "avatarKey", "画像が不正です");
      verifyNoInteractions(userMapper);
    }

    @Test
    void 自分がアイコン用にアップロードした画像でなければ400() {
      when(uploadMapper.existsAvatar(ALICE, "avatars/2/others.png")).thenReturn(false);

      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> userService.updateMe(ALICE, request("名前", "", "avatars/2/others.png", null)));

      assertField(e, "avatarKey", "画像が不正です");
      verify(userMapper, never())
          .updateProfile(anyLong(), anyString(), any(), any(), anyBoolean());
    }

    /**
     * アイコン変更のデシジョンテーブル. 古いアイコンを消すのは「差し替え（別のキー）」か「既定に戻す」で、古いアイコンがあるときだけ.
     */
    @ParameterizedTest(name = "新={0}, 既定に戻す={1}, 旧={2} → 旧を削除 {3}")
    @CsvSource({
        "    ,      , old.png, false",
        "new.png,   , old.png, true",
        "old.png,   , old.png, false",
        "new.png,   ,        , false",
        "    , true , old.png, true",
        "    , true ,        , false"})
    void 古いアイコンは差し替えか既定に戻したときだけコミット後に削除する(
        String newKey, Boolean remove, String oldKey, boolean deleted) {
      if (newKey != null) {
        when(uploadMapper.existsAvatar(ALICE, newKey)).thenReturn(true);
      }
      stubUpdated(oldKey);

      userService.updateMe(ALICE, request("名前", "", newKey, remove));

      verify(userMapper).updateProfile(ALICE, "名前", null, newKey, Boolean.TRUE.equals(remove));
      if (deleted) {
        verify(uploadMapper).deleteByKeys(List.of(oldKey));
        verify(imageStorage).deleteAfterCommit(List.of(oldKey));
      } else {
        verify(uploadMapper, never()).deleteByKeys(anyList());
        verify(imageStorage, never()).deleteAfterCommit(anyList());
      }
    }

    @Test
    void ユーザーが削除されていて更新できなければ401() {
      when(userMapper.updateProfile(anyLong(), anyString(), any(), any(), anyBoolean()))
          .thenReturn(0);

      assertThatThrownBy(() -> userService.updateMe(ALICE, request("名前", "", null, null)))
          .isInstanceOf(UnauthenticatedException.class);
    }

    private void stubUpdated(String oldAvatarKey) {
      when(userMapper.findAvatarKeyForUpdate(ALICE)).thenReturn(oldAvatarKey);
      when(userMapper.updateProfile(anyLong(), anyString(), any(), any(), anyBoolean()))
          .thenReturn(1);
      when(userMapper.findProfileById(ALICE, ALICE)).thenReturn(Optional.of(profile(ALICE, "alice")));
    }

    private UpdateProfileRequest request(
        String displayName, String bio, String avatarKey, Boolean removeAvatar) {
      return new UpdateProfileRequest(displayName, bio, avatarKey, removeAvatar);
    }
  }
}
