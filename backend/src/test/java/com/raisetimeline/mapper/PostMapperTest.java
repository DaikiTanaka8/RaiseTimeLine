package com.raisetimeline.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.raisetimeline.MapperTestBase;
import com.raisetimeline.entity.Post;
import com.raisetimeline.entity.PostImage;
import com.raisetimeline.entity.PostWithAuthor;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * PostMapper の SQL を PostgreSQL で確かめる（F05〜F08）.
 *
 * <p>観点: 並び順（R10）・カーソル境界（R14）・フォロー中の絞り込み（R11）・件数の集計（N+1 対策の相関サブクエリ）・
 * 新着件数の上限・CASCADE 削除（R09）・本文の CHECK 制約（R01）.
 */
class PostMapperTest extends MapperTestBase {

  @Autowired
  private PostMapper postMapper;

  private long alice;
  private long bob;
  private long carol;

  @BeforeEach
  void createUsers() {
    alice = data.insertUser("alice", "アリス");
    bob = data.insertUser("bob", "ボブ");
    carol = data.insertUser("carol", "キャロル");
  }

  @Nested
  class 登録と取得 {

    @Test
    void 登録すると採番されたIDが設定され_作成日時と更新日時が同じになる() {
      Post post = new Post();
      post.setUserId(alice);
      post.setBody("こんにちは");
      postMapper.insert(post);

      assertThat(post.getId()).isNotNull();
      Post found = postMapper.findById(post.getId()).orElseThrow();
      assertThat(found.getUserId()).isEqualTo(alice);
      assertThat(found.getBody()).isEqualTo("こんにちは");
      assertThat(found.getCreatedAt()).isNotNull().isEqualTo(found.getUpdatedAt());
    }

    @Test
    void 存在しないIDは空_existsByIdはfalse() {
      assertThat(postMapper.findById(999)).isEmpty();
      assertThat(postMapper.findByIdWithAuthor(999, alice)).isEmpty();
      assertThat(postMapper.existsById(999)).isFalse();
    }

    @Test
    void 投稿者の情報といいね数_コメント数_閲覧者のいいね済みを1回で取得できる() {
      long postId = data.insertPost(alice, "本文", BASE);
      data.insertLike(alice, postId);
      data.insertLike(bob, postId);
      data.insertComment(postId, carol, "コメント1", BASE.plusMinutes(1));
      data.insertComment(postId, bob, "コメント2", BASE.plusMinutes(2));
      data.insertComment(postId, bob, "コメント3", BASE.plusMinutes(3));

      PostWithAuthor byBob = postMapper.findByIdWithAuthor(postId, bob).orElseThrow();
      assertThat(byBob.getAuthorHandle()).isEqualTo("alice");
      assertThat(byBob.getAuthorDisplayName()).isEqualTo("アリス");
      assertThat(byBob.getAuthorAvatarKey()).isNull();
      assertThat(byBob.getLikeCount()).isEqualTo(2);
      assertThat(byBob.getCommentCount()).isEqualTo(3);
      assertThat(byBob.isLikedByMe()).isTrue();

      PostWithAuthor byCarol = postMapper.findByIdWithAuthor(postId, carol).orElseThrow();
      assertThat(byCarol.isLikedByMe()).as("いいね済みは閲覧者ごとに判定する").isFalse();
      assertThat(byCarol.getLikeCount()).isEqualTo(2);
    }

    @Test
    void 本文は280文字まで保存でき_絵文字も1文字として数える() {
      long id1 = data.insertPost(alice, "a".repeat(280), BASE);
      long id2 = data.insertPost(alice, "😀".repeat(280), BASE);

      assertThat(postMapper.findById(id1).orElseThrow().getBody()).hasSize(280);
      assertThat(postMapper.findById(id2).orElseThrow().getBody().codePointCount(0, 560))
          .isEqualTo(280);
    }

    @Test
    void 本文が281文字だとDBの制約で拒否される() {
      Post post = new Post();
      post.setUserId(alice);
      post.setBody("a".repeat(281));

      assertThatThrownBy(() -> postMapper.insert(post))
          .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 存在しないユーザーの投稿は外部キー制約で拒否される() {
      Post post = new Post();
      post.setUserId(999L);
      post.setBody("本文");

      assertThatThrownBy(() -> postMapper.insert(post))
          .isInstanceOf(DataIntegrityViolationException.class);
    }
  }

  @Nested
  class 編集と削除 {

    @Test
    void 本文を更新すると更新日時が作成日時より新しくなる() {
      long postId = data.insertPost(alice, "前", BASE);

      assertThat(postMapper.updateBody(postId, "後")).isEqualTo(1);

      Post found = postMapper.findById(postId).orElseThrow();
      assertThat(found.getBody()).isEqualTo("後");
      assertThat(found.getUpdatedAt()).isAfter(found.getCreatedAt());
    }

    @Test
    void 存在しない投稿の更新と削除は0件() {
      assertThat(postMapper.updateBody(999, "x")).isZero();
      assertThat(postMapper.delete(999)).isZero();
    }

    @Test
    void 投稿を削除するとコメント_いいね_添付画像も削除され_アップロードの記録は残る() {
      long postId = data.insertPost(alice, "本文", BASE);
      long otherPostId = data.insertPost(bob, "残る投稿", BASE);
      data.insertComment(postId, bob, "コメント", BASE);
      data.insertComment(otherPostId, alice, "残るコメント", BASE);
      data.insertLike(bob, postId);
      data.insertLike(alice, otherPostId);
      data.insertUpload("posts/a.png", alice, "post", BASE);
      data.insertPostImage(postId, "posts/a.png", 0);

      assertThat(postMapper.delete(postId)).isEqualTo(1);

      assertThat(postMapper.existsById(postId)).isFalse();
      assertThat(data.count("comments")).isEqualTo(1);
      assertThat(data.count("likes")).isEqualTo(1);
      assertThat(data.count("post_images")).isZero();
      assertThat(data.count("uploads"))
          .as("S3 の削除と一緒に Service が消す. FK の CASCADE では消えない").isEqualTo(1);
    }
  }

  @Nested
  class 添付画像 {

    @Test
    void 指定した順に表示順0から登録され_複数投稿の画像を投稿ID順_表示順にまとめて取得できる() {
      long post1 = data.insertPost(alice, "1", BASE);
      long post2 = data.insertPost(alice, "2", BASE);
      for (String key : List.of("k1", "k2", "k3", "k4", "k5")) {
        data.insertUpload(key, alice, "post", BASE);
      }
      postMapper.insertImages(post2, List.of("k5"));
      postMapper.insertImages(post1, List.of("k3", "k1", "k4", "k2"));

      List<PostImage> images = postMapper.findImagesByPostIds(List.of(post2, post1));
      assertThat(images).extracting(PostImage::getPostId, PostImage::getImageKey,
              PostImage::getSortOrder)
          .containsExactly(
              tuple(post1, "k3", 0),
              tuple(post1, "k1", 1),
              tuple(post1, "k4", 2),
              tuple(post1, "k2", 3),
              tuple(post2, "k5", 0));
      assertThat(postMapper.findImageKeys(post1)).containsExactly("k3", "k1", "k4", "k2");
      assertThat(postMapper.countImages(post1)).isEqualTo(4);
      assertThat(postMapper.countImages(post2)).isEqualTo(1);
    }

    @Test
    void 画像のない投稿は空リストと0件() {
      long postId = data.insertPost(alice, "本文", BASE);

      assertThat(postMapper.findImagesByPostIds(List.of(postId))).isEmpty();
      assertThat(postMapper.findImageKeys(postId)).isEmpty();
      assertThat(postMapper.countImages(postId)).isZero();
    }

    @Test
    void 同じ画像を2つの投稿に使うとUNIQUE制約で拒否される() {
      long post1 = data.insertPost(alice, "1", BASE);
      long post2 = data.insertPost(alice, "2", BASE);
      data.insertUpload("k1", alice, "post", BASE);
      postMapper.insertImages(post1, List.of("k1"));

      assertThatThrownBy(() -> postMapper.insertImages(post2, List.of("k1")))
          .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void アップロードの記録がない画像は外部キー制約で拒否される() {
      long postId = data.insertPost(alice, "1", BASE);

      assertThatThrownBy(() -> postMapper.insertImages(postId, List.of("not-uploaded")))
          .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 画像5枚目は表示順のCHECK制約で拒否される() {
      long postId = data.insertPost(alice, "1", BASE);
      List<String> keys = List.of("k1", "k2", "k3", "k4", "k5");
      keys.forEach(key -> data.insertUpload(key, alice, "post", BASE));

      assertThatThrownBy(() -> postMapper.insertImages(postId, keys))
          .isInstanceOf(DataIntegrityViolationException.class);
    }
  }

  @Nested
  class タイムライン {

    @Test
    void すべてタブは全員の投稿を作成日時の新しい順_同時刻はIDの大きい順に返す() {
      long old = data.insertPost(alice, "古い", BASE);
      long sameTime1 = data.insertPost(bob, "同時刻1", BASE.plusMinutes(1));
      long sameTime2 = data.insertPost(carol, "同時刻2", BASE.plusMinutes(1));
      long newest = data.insertPost(alice, "新しい", BASE.plusMinutes(2));

      List<PostWithAuthor> rows = postMapper.findTimeline(alice, false, null, null, 20);

      assertThat(rows).extracting(PostWithAuthor::getId)
          .containsExactly(newest, sameTime2, sameTime1, old);
    }

    @Test
    void フォロー中タブは自分とフォロー中ユーザーの投稿だけ() {
      long own = data.insertPost(alice, "自分", BASE);
      long followee = data.insertPost(bob, "フォロー中", BASE.plusMinutes(1));
      data.insertPost(carol, "フォローしていない", BASE.plusMinutes(2));
      data.insertFollow(alice, bob, BASE);
      data.insertFollow(carol, alice, BASE);

      List<PostWithAuthor> rows = postMapper.findTimeline(alice, true, null, null, 20);

      assertThat(rows).extracting(PostWithAuthor::getId).containsExactly(followee, own);
    }

    @Test
    void 誰もフォローしていなくてもフォロー中タブに自分の投稿は出る() {
      long own = data.insertPost(alice, "自分", BASE);
      data.insertPost(bob, "他人", BASE);

      assertThat(postMapper.findTimeline(alice, true, null, null, 20))
          .extracting(PostWithAuthor::getId).containsExactly(own);
    }

    @Test
    void 指定件数までしか返さない() {
      for (int i = 0; i < 5; i++) {
        data.insertPost(alice, "投稿" + i, BASE.plusMinutes(i));
      }

      assertThat(postMapper.findTimeline(alice, false, null, null, 3)).hasSize(3);
    }

    @Test
    void カーソルより古い投稿だけを返し_同時刻ならIDの小さいものが続きになる() {
      long p1 = data.insertPost(alice, "1", BASE);
      long p2 = data.insertPost(alice, "2", BASE.plusMinutes(1));
      long p3 = data.insertPost(alice, "3", BASE.plusMinutes(1));
      data.insertPost(alice, "4", BASE.plusMinutes(2));

      // 同時刻の 2 件のうち ID の大きい p3 まで見た → 続きは同時刻の p2 から
      List<PostWithAuthor> rows = postMapper.findTimeline(
          alice, false, BASE.plusMinutes(1), p3, 20);

      assertThat(rows).extracting(PostWithAuthor::getId).containsExactly(p2, p1);
    }

    @Test
    void 最後の投稿をカーソルにすると空() {
      long p1 = data.insertPost(alice, "1", BASE);

      assertThat(postMapper.findTimeline(alice, false, BASE, p1, 20)).isEmpty();
    }

    @Test
    void 一覧でもいいね数_コメント数_いいね済みを投稿ごとに集計する() {
      long p1 = data.insertPost(alice, "1", BASE);
      long p2 = data.insertPost(bob, "2", BASE.plusMinutes(1));
      data.insertLike(alice, p1);
      data.insertLike(bob, p1);
      data.insertComment(p2, alice, "c", BASE);

      List<PostWithAuthor> rows = postMapper.findTimeline(alice, false, null, null, 20);

      assertThat(rows).extracting(PostWithAuthor::getId, PostWithAuthor::getLikeCount,
              PostWithAuthor::getCommentCount, PostWithAuthor::isLikedByMe)
          .containsExactly(
              tuple(p2, 0L, 1L, false),
              tuple(p1, 2L, 0L, true));
    }

    @Test
    void プロフィールの投稿一覧はそのユーザーの投稿だけを新しい順_カーソルで続きを取得できる() {
      long a1 = data.insertPost(alice, "a1", BASE);
      data.insertPost(bob, "b1", BASE.plusMinutes(1));
      long a2 = data.insertPost(alice, "a2", BASE.plusMinutes(2));
      long a3 = data.insertPost(alice, "a3", BASE.plusMinutes(3));

      assertThat(postMapper.findByUserId(alice, bob, null, null, 20))
          .extracting(PostWithAuthor::getId).containsExactly(a3, a2, a1);
      assertThat(postMapper.findByUserId(alice, bob, BASE.plusMinutes(2), a2, 20))
          .extracting(PostWithAuthor::getId).containsExactly(a1);
      assertThat(postMapper.findByUserId(alice, bob, null, null, 2)).hasSize(2);
    }
  }

  @Nested
  class 新着件数 {

    @Test
    void sinceより新しい自分以外の投稿を数える() {
      long since = data.insertPost(bob, "基準", BASE);
      data.insertPost(bob, "新しい", BASE.plusMinutes(1));
      data.insertPost(carol, "新しい", BASE.plusMinutes(2));
      data.insertPost(alice, "自分の投稿は数えない", BASE.plusMinutes(3));
      data.insertPost(bob, "古い", BASE.minusMinutes(1));

      assertThat(postMapper.countNewer(alice, false, BASE, since, 100)).isEqualTo(2);
    }

    @Test
    void 基準と同時刻ならIDが大きいものだけ新しいとみなす() {
      long smaller = data.insertPost(bob, "同時刻・小", BASE);
      long since = data.insertPost(bob, "基準", BASE);
      long larger = data.insertPost(bob, "同時刻・大", BASE);

      assertThat(smaller).isLessThan(since);
      assertThat(larger).isGreaterThan(since);
      assertThat(postMapper.countNewer(alice, false, BASE, since, 100)).isEqualTo(1);
    }

    @Test
    void sinceがnullなら自分以外の全件を数える() {
      data.insertPost(bob, "1", BASE);
      data.insertPost(carol, "2", BASE);
      data.insertPost(alice, "自分", BASE);

      assertThat(postMapper.countNewer(alice, false, null, null, 100)).isEqualTo(2);
    }

    @Test
    void フォロー中タブではフォロー中ユーザーの投稿だけを数える() {
      data.insertFollow(alice, bob, BASE);
      data.insertPost(bob, "フォロー中", BASE.plusMinutes(1));
      data.insertPost(carol, "フォロー外", BASE.plusMinutes(1));

      assertThat(postMapper.countNewer(alice, true, null, null, 100)).isEqualTo(1);
    }

    @Test
    void 上限の件数で数えるのをやめる() {
      for (int i = 0; i < 5; i++) {
        data.insertPost(bob, "投稿" + i, BASE.plusMinutes(i));
      }

      assertThat(postMapper.countNewer(alice, false, null, null, 4)).isEqualTo(4);
      assertThat(postMapper.countNewer(alice, false, null, null, 5)).isEqualTo(5);
      assertThat(postMapper.countNewer(alice, false, null, null, 6)).isEqualTo(5);
    }
  }

}
