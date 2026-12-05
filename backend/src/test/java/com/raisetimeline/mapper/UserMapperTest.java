package com.raisetimeline.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import com.raisetimeline.MapperTestBase;
import com.raisetimeline.entity.User;
import com.raisetimeline.entity.UserProfile;
import com.raisetimeline.exception.ConflictException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/**
 * UserMapper の SQL を PostgreSQL で確かめる（F01・F03・F04・F14・F15）.
 *
 * <p>観点: 一意制約（R12. handle は大文字小文字を区別しない）・CHECK 制約・フォロー数の集計・
 * フォロー一覧のカーソル境界・検索の並び（完全一致 → 前方一致 → その他）と LIKE のエスケープ・メールアドレスを検索しないこと.
 */
class UserMapperTest extends MapperTestBase {

  @Autowired
  private UserMapper userMapper;

  @Nested
  class 登録と制約 {

    @Test
    void 登録すると採番されたIDが設定され_UTCの作成日時が入る() {
      User user = newUser("taro@example.com", "Taro");
      userMapper.insert(user);

      assertThat(user.getId()).isNotNull();
      User found = userMapper.findById(user.getId()).orElseThrow();
      assertThat(found.getHandle()).isEqualTo("Taro");
      assertThat(found.getCreatedAt()).isNotNull();
      assertThat(found.getBio()).isNull();
      assertThat(found.getAvatarKey()).isNull();
      assertThat(userMapper.findByEmail("taro@example.com")).isPresent();
      assertThat(userMapper.existsByHandleIgnoreCase("tArO")).isTrue();
      assertThat(userMapper.existsByEmail("taro@example.com")).isTrue();
      assertThat(userMapper.existsByEmail("nobody@example.com")).isFalse();
      assertThat(userMapper.existsByHandleIgnoreCase("nobody")).isFalse();
    }

    @Test
    void 存在しないユーザーは空() {
      assertThat(userMapper.findById(999)).isEmpty();
      assertThat(userMapper.findByEmail("nobody@example.com")).isEmpty();
      assertThat(userMapper.findIdByHandle("nobody")).isEmpty();
      assertThat(userMapper.findProfileByHandle("nobody", 1)).isEmpty();
      assertThat(userMapper.findProfileById(999, 1)).isEmpty();
      assertThat(userMapper.findAvatarKeyForUpdate(999)).isNull();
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
    void 大文字を含むemailはDBのCHECK制約で拒否される() {
      assertThat(catchThrowableOfType(DataIntegrityViolationException.class,
          () -> userMapper.insert(newUser("Taro@example.com", "taro")))).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "abcdefghijklmnop", "ta-ro", "たろう", "ta ro"})
    void 形式が正しくないhandleはDBのCHECK制約で拒否される(String handle) {
      assertThat(catchThrowableOfType(DataIntegrityViolationException.class,
          () -> userMapper.insert(newUser("taro@example.com", handle)))).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "abcdefghijklmno", "A_1"})
    void handleは3文字から15文字の英数字とアンダースコアなら登録できる(String handle) {
      User user = newUser("taro@example.com", handle);
      userMapper.insert(user);

      assertThat(user.getId()).isNotNull();
    }
  }

  @Nested
  class プロフィール {

    @Test
    void handleの大文字小文字を区別せずに取得でき_フォロー数とフォロワー数と閲覧者のフォロー済みを返す() {
      long alice = data.insertUser("Alice", "アリス");
      long bob = data.insertUser("bob", "ボブ");
      long carol = data.insertUser("carol", "キャロル");
      data.insertFollow(alice, bob, BASE);
      data.insertFollow(alice, carol, BASE);
      data.insertFollow(bob, alice, BASE);

      UserProfile byBob = userMapper.findProfileByHandle("ALICE", bob).orElseThrow();
      assertThat(byBob.getId()).isEqualTo(alice);
      assertThat(byBob.getHandle()).isEqualTo("Alice");
      assertThat(byBob.getFollowingCount()).isEqualTo(2);
      assertThat(byBob.getFollowerCount()).isEqualTo(1);
      assertThat(byBob.isFollowedByMe()).isTrue();

      assertThat(userMapper.findProfileByHandle("alice", carol).orElseThrow().isFollowedByMe())
          .as("フォロー済みは閲覧者ごとに判定する").isFalse();
      assertThat(userMapper.findProfileById(alice, alice).orElseThrow().isFollowedByMe())
          .as("自分自身はフォローできないので false").isFalse();
      assertThat(userMapper.findIdByHandle("aLiCe")).contains(alice);
    }

    @Test
    void 表示名と自己紹介を更新でき_アイコンは指定しなければ変えない() {
      long alice = data.insertUser("alice", "アリス");
      data.insertUpload("avatars/1.png", alice, "avatar", BASE);
      data.setAvatar(alice, "avatars/1.png");

      assertThat(userMapper.updateProfile(alice, "新しい名前", "自己紹介", null, false)).isEqualTo(1);

      User found = userMapper.findById(alice).orElseThrow();
      assertThat(found.getDisplayName()).isEqualTo("新しい名前");
      assertThat(found.getBio()).isEqualTo("自己紹介");
      assertThat(found.getAvatarKey()).isEqualTo("avatars/1.png");
      assertThat(found.getUpdatedAt()).isAfterOrEqualTo(found.getCreatedAt());
    }

    @Test
    void アイコンを差し替え_既定に戻せる() {
      long alice = data.insertUser("alice", "アリス");
      data.insertUpload("avatars/1.png", alice, "avatar", BASE);
      data.insertUpload("avatars/2.png", alice, "avatar", BASE);
      data.setAvatar(alice, "avatars/1.png");

      userMapper.updateProfile(alice, "アリス", null, "avatars/2.png", false);
      assertThat(userMapper.findAvatarKeyForUpdate(alice)).isEqualTo("avatars/2.png");

      userMapper.updateProfile(alice, "アリス", null, null, true);
      assertThat(userMapper.findAvatarKeyForUpdate(alice)).isNull();
    }

    @Test
    void アップロードの記録がない画像はアイコンにできない() {
      long alice = data.insertUser("alice", "アリス");

      assertThat(catchThrowableOfType(DataIntegrityViolationException.class,
          () -> userMapper.updateProfile(alice, "アリス", null, "missing.png", false))).isNotNull();
    }

    @Test
    void 存在しないユーザーの更新は0件() {
      assertThat(userMapper.updateProfile(999, "名前", null, null, false)).isZero();
    }
  }

  @Nested
  class フォロー一覧 {

    @Test
    void フォロー中はフォロー日時の新しい順_同時刻はユーザーIDの大きい順で_カーソルで続きを取得できる() {
      long alice = data.insertUser("alice", "アリス");
      long bob = data.insertUser("bob", "ボブ");
      long carol = data.insertUser("carol", "キャロル");
      long dave = data.insertUser("dave", "デイブ");
      data.insertFollow(alice, bob, BASE);
      data.insertFollow(alice, carol, BASE.plusMinutes(1));
      data.insertFollow(alice, dave, BASE.plusMinutes(1));
      data.insertFollow(bob, carol, BASE.plusMinutes(5));

      List<UserProfile> first = userMapper.findFollowing(alice, bob, null, null, 20);
      assertThat(first).extracting(UserProfile::getId).containsExactly(dave, carol, bob);
      assertThat(first.getFirst().getFollowedAt()).isEqualTo(BASE.plusMinutes(1));
      assertThat(first).extracting(UserProfile::isFollowedByMe)
          .as("閲覧者 bob から見たフォロー状態").containsExactly(false, true, false);

      assertThat(userMapper.findFollowing(alice, bob, BASE.plusMinutes(1), dave, 20))
          .extracting(UserProfile::getId).containsExactly(carol, bob);
      assertThat(userMapper.findFollowing(alice, bob, null, null, 2)).hasSize(2);
    }

    @Test
    void フォロワーはフォローしている側のユーザーを返す() {
      long alice = data.insertUser("alice", "アリス");
      long bob = data.insertUser("bob", "ボブ");
      long carol = data.insertUser("carol", "キャロル");
      data.insertFollow(bob, alice, BASE);
      data.insertFollow(carol, alice, BASE.plusMinutes(1));
      data.insertFollow(alice, bob, BASE.plusMinutes(2));

      assertThat(userMapper.findFollowers(alice, alice, null, null, 20))
          .extracting(UserProfile::getId, UserProfile::isFollowedByMe)
          .containsExactly(tuple(carol, false), tuple(bob, true));
      assertThat(userMapper.findFollowers(alice, alice, BASE.plusMinutes(1), carol, 20))
          .extracting(UserProfile::getId).containsExactly(bob);
      assertThat(userMapper.findFollowers(carol, alice, null, null, 20)).isEmpty();
    }
  }

  @Nested
  class 検索 {

    private long viewer;

    @BeforeEach
    void createViewer() {
      viewer = data.insertUser("viewer", "見る人", BASE.minusDays(10));
    }

    @Test
    void handleの完全一致_前方一致_その他の順で_同順位は登録日時の新しい順に並ぶ() {
      long contains = data.insertUser("my_tanaka", "その他", BASE.plusMinutes(5));
      long exact = data.insertUser("Tanaka", "完全一致", BASE);
      long prefixOld = data.insertUser("tanaka_a", "前方一致・古い", BASE.plusMinutes(1));
      long prefixNew = data.insertUser("tanaka_b", "前方一致・新しい", BASE.plusMinutes(2));
      long byName = data.insertUser("someone", "田中tanaka", BASE.plusMinutes(3));
      data.insertUser("suzuki", "鈴木", BASE.plusMinutes(4));

      List<UserProfile> rows = search("tanaka", null, null, null, 20);

      assertThat(rows).extracting(UserProfile::getId, UserProfile::getMatchRank)
          .containsExactly(
              tuple(exact, 0), tuple(prefixNew, 1), tuple(prefixOld, 1),
              tuple(contains, 2), tuple(byName, 2));
    }

    @Test
    void 検索語がなければ自分以外の全員を登録日時の新しい順に返す() {
      long u1 = data.insertUser("user1", "1", BASE);
      long u2 = data.insertUser("user2", "2", BASE.plusMinutes(1));

      assertThat(search(null, null, null, null, 20))
          .extracting(UserProfile::getId, UserProfile::getMatchRank)
          .containsExactly(tuple(u2, 0), tuple(u1, 0));
    }

    @Test
    void 自分自身は検索結果に含めない() {
      assertThat(search("viewer", null, null, null, 20)).isEmpty();
    }

    @Test
    void 表示名でも大文字小文字を区別せずに検索できる() {
      long user = data.insertUser("someone", "Yamada Taro", BASE);

      assertThat(search("TARO", null, null, null, 20))
          .extracting(UserProfile::getId).containsExactly(user);
    }

    @Test
    void メールアドレスは検索対象にしない() {
      data.insertUser("someone", "誰か", BASE);

      assertThat(search("example.com", null, null, null, 20)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"%", "_", "\\"})
    void LIKEの特殊文字はエスケープすればその文字そのものとして検索される(String special) {
      data.insertUser("plain", "普通の名前", BASE);
      long hit = data.insertUser("special", "記号" + special + "入り", BASE);

      assertThat(search(special, null, null, null, 20))
          .extracting(UserProfile::getId).containsExactly(hit);
    }

    @Test
    void カーソルの続きは同順位の古いユーザーから_次に下の順位へ進む() {
      long exact = data.insertUser("tanaka", "完全一致", BASE);
      long prefixOld = data.insertUser("tanaka_a", "前方一致・古い", BASE.plusMinutes(1));
      long prefixNew = data.insertUser("tanaka_b", "前方一致・新しい", BASE.plusMinutes(2));
      long contains = data.insertUser("my_tanaka", "その他", BASE.plusMinutes(5));

      assertThat(exact).isPositive();
      assertThat(search("tanaka", 1, BASE.plusMinutes(2), prefixNew, 20))
          .extracting(UserProfile::getId).containsExactly(prefixOld, contains);
      assertThat(search("tanaka", 2, BASE.plusMinutes(5), contains, 20)).isEmpty();
      assertThat(search("tanaka", null, null, null, 2)).hasSize(2);
    }

    private List<UserProfile> search(String q, Integer cursorRank,
        LocalDateTime cursorCreatedAt, Long cursorId, int limit) {
      String escaped = q == null ? "" : escapeLike(q);
      return userMapper.search(viewer, q, "%" + escaped + "%", escaped + "%",
          cursorRank, cursorCreatedAt, cursorId, limit);
    }
  }

  /** UserService と同じエスケープ（% _ \ をリテラルとして扱う）. */
  private static String escapeLike(String s) {
    return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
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
