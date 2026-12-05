package com.raisetimeline.service;

import com.raisetimeline.entity.Comment;
import com.raisetimeline.entity.CommentWithAuthor;
import com.raisetimeline.entity.Post;
import com.raisetimeline.entity.PostWithAuthor;
import com.raisetimeline.entity.User;
import com.raisetimeline.entity.UserProfile;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

/** サービス単体テスト用のエンティティ（Mapper のモックが返す値）. */
final class Fixtures {

  static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

  private Fixtures() {
  }

  static User user(long id, String handle) {
    User user = new User();
    user.setId(id);
    user.setEmail(handle + "@example.com");
    user.setPasswordHash("hash-" + handle);
    user.setHandle(handle);
    user.setDisplayName(handle + "さん");
    user.setCreatedAt(BASE);
    user.setUpdatedAt(BASE);
    return user;
  }

  static Post post(long id, long userId, String body) {
    Post post = new Post();
    post.setId(id);
    post.setUserId(userId);
    post.setBody(body);
    post.setCreatedAt(BASE);
    post.setUpdatedAt(BASE);
    return post;
  }

  static PostWithAuthor postWithAuthor(long id, LocalDateTime createdAt) {
    PostWithAuthor post = new PostWithAuthor();
    post.setId(id);
    post.setBody("本文" + id);
    post.setCreatedAt(createdAt);
    post.setUpdatedAt(createdAt);
    post.setAuthorHandle("alice");
    post.setAuthorDisplayName("アリス");
    return post;
  }

  /** ID が count から 1 まで、作成日時が新しい順の投稿（タイムラインの並び）. */
  static List<PostWithAuthor> posts(int count) {
    return IntStream.range(0, count)
        .mapToObj(i -> postWithAuthor(count - i, BASE.minusMinutes(i)))
        .toList();
  }

  static Comment comment(long id, long postId, long userId, String body) {
    Comment comment = new Comment();
    comment.setId(id);
    comment.setPostId(postId);
    comment.setUserId(userId);
    comment.setBody(body);
    comment.setCreatedAt(BASE);
    comment.setUpdatedAt(BASE);
    return comment;
  }

  static CommentWithAuthor commentWithAuthor(long id, LocalDateTime createdAt) {
    CommentWithAuthor comment = new CommentWithAuthor();
    comment.setId(id);
    comment.setBody("コメント" + id);
    comment.setCreatedAt(createdAt);
    comment.setUpdatedAt(createdAt);
    comment.setAuthorHandle("bob");
    comment.setAuthorDisplayName("ボブ");
    return comment;
  }

  /** ID が 1 から count まで、作成日時が古い順のコメント（コメント一覧の並び）. */
  static List<CommentWithAuthor> comments(int count) {
    return IntStream.rangeClosed(1, count)
        .mapToObj(i -> commentWithAuthor(i, BASE.plusMinutes(i)))
        .toList();
  }

  static UserProfile profile(long id, String handle) {
    UserProfile user = new UserProfile();
    user.setId(id);
    user.setHandle(handle);
    user.setDisplayName(handle + "さん");
    user.setCreatedAt(BASE);
    user.setFollowedAt(BASE.plusMinutes(id));
    return user;
  }

  /** ID が count から 1 までのユーザー. */
  static List<UserProfile> profiles(int count) {
    return IntStream.range(0, count)
        .mapToObj(i -> profile(count - i, "user" + (count - i)))
        .toList();
  }
}
