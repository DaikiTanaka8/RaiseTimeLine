package com.raisetimeline.service;

import com.raisetimeline.dto.PostPageResponse;
import com.raisetimeline.dto.UpdateProfileRequest;
import com.raisetimeline.dto.UserPageResponse;
import com.raisetimeline.dto.UserResponse;
import com.raisetimeline.entity.PostWithAuthor;
import com.raisetimeline.entity.UserProfile;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.exception.UnauthenticatedException;
import com.raisetimeline.mapper.PostMapper;
import com.raisetimeline.mapper.UploadMapper;
import com.raisetimeline.mapper.UserMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * プロフィール表示（F03）・プロフィール編集（F04）・フォロー／フォロワー一覧（F14）・ユーザー検索（F15）.
 *
 * <p>応答にメールアドレスは含めない（自分自身のプロフィールでも同じ. 自分の email は GET /auth/me のみ）.
 */
@Service
public class UserService {

  /** 表示名の最大文字数. */
  static final int MAX_DISPLAY_NAME_LENGTH = 30;
  /** 自己紹介の最大文字数. */
  static final int MAX_BIO_LENGTH = 160;
  /** 1 ページの件数（R14）. */
  static final int PAGE_SIZE = 20;
  /** 検索語の最大文字数（F15）. */
  static final int MAX_SEARCH_LENGTH = 50;

  private final UserMapper userMapper;
  private final PostMapper postMapper;
  private final UploadMapper uploadMapper;
  private final ImageStorage imageStorage;
  private final PostResponseAssembler postAssembler;

  public UserService(UserMapper userMapper, PostMapper postMapper, UploadMapper uploadMapper,
      ImageStorage imageStorage, PostResponseAssembler postAssembler) {
    this.userMapper = userMapper;
    this.postMapper = postMapper;
    this.uploadMapper = uploadMapper;
    this.imageStorage = imageStorage;
    this.postAssembler = postAssembler;
  }

  /**
   * プロフィール（F03）. handle の大文字小文字は区別しない.
   *
   * @throws NotFoundException ユーザーが存在しない
   */
  @Transactional(readOnly = true)
  public UserResponse getProfile(long viewerId, String handle) {
    return userMapper.findProfileByHandle(handle, viewerId)
        .map(this::toResponse)
        .orElseThrow(NotFoundException::user);
  }

  /**
   * そのユーザーの投稿一覧の 1 ページ（20 件. 新しい順）.
   *
   * @throws NotFoundException ユーザーが存在しない
   * @throws BadRequestException cursor が正しくない
   */
  @Transactional(readOnly = true)
  public PostPageResponse getPosts(long viewerId, String handle, String cursor) {
    long userId = requireUserId(handle);
    PostCursor after = cursor == null ? null : PostCursor.decode(cursor);
    // 1 件多く取得して、次のページがあるかを判定する
    List<PostWithAuthor> rows = postMapper.findByUserId(
        userId,
        viewerId,
        after == null ? null : after.createdAt(),
        after == null ? null : after.id(),
        PAGE_SIZE + 1);

    boolean hasNext = rows.size() > PAGE_SIZE;
    List<PostWithAuthor> page = hasNext ? rows.subList(0, PAGE_SIZE) : rows;
    String nextCursor = hasNext ? PostCursor.of(page.getLast()).encode() : null;
    // 新着件数の確認はタイムラインだけなので newestCursor は返さない
    return new PostPageResponse(postAssembler.toResponses(page), nextCursor, null);
  }

  /**
   * handle のユーザーがフォローしているユーザー（F14）. followedByMe は閲覧者（viewerId）から見た状態.
   *
   * @throws NotFoundException ユーザーが存在しない
   * @throws BadRequestException cursor が正しくない
   */
  @Transactional(readOnly = true)
  public UserPageResponse getFollowing(long viewerId, String handle, String cursor) {
    long userId = requireUserId(handle);
    return toPage(cursor,
        (at, id, limit) -> userMapper.findFollowing(userId, viewerId, at, id, limit));
  }

  /**
   * handle のユーザーのフォロワー（F14）. followedByMe は閲覧者（viewerId）から見た状態.
   *
   * @throws NotFoundException ユーザーが存在しない
   * @throws BadRequestException cursor が正しくない
   */
  @Transactional(readOnly = true)
  public UserPageResponse getFollowers(long viewerId, String handle, String cursor) {
    long userId = requireUserId(handle);
    return toPage(cursor,
        (at, id, limit) -> userMapper.findFollowers(userId, viewerId, at, id, limit));
  }

  /**
   * ユーザー検索（F15）. handle・表示名の部分一致（大文字小文字を区別しない）で、自分自身は含めない.
   * 並びは handle の完全一致 → 前方一致 → その他、同順位は登録日時の新しい順.
   * 検索語が空なら「新しく参加したユーザー」（登録日時の新しい順）.
   *
   * @param q 検索語. 前後の空白と先頭の {@code @} を除く. null は空と同じ
   * @throws BadRequestException 検索語が 50 文字を超える、または cursor が正しくない
   */
  @Transactional(readOnly = true)
  public UserPageResponse search(long viewerId, String q, String cursor) {
    String term = normalizeSearchTerm(q);
    if (codePoints(term) > MAX_SEARCH_LENGTH) {
      throw BadRequestException.field("q", MAX_SEARCH_LENGTH + "文字以内で入力してください");
    }
    UserSearchCursor after = cursor == null ? null : UserSearchCursor.decode(cursor);
    String escaped = escapeLike(term);
    // 1 件多く取得して、次のページがあるかを判定する
    List<UserProfile> rows = userMapper.search(
        viewerId,
        term.isEmpty() ? null : term,
        "%" + escaped + "%",
        escaped + "%",
        after == null ? null : after.rank(),
        after == null ? null : after.createdAt(),
        after == null ? null : after.id(),
        PAGE_SIZE + 1);

    boolean hasNext = rows.size() > PAGE_SIZE;
    List<UserProfile> page = hasNext ? rows.subList(0, PAGE_SIZE) : rows;
    String nextCursor = hasNext ? UserSearchCursor.of(page.getLast()).encode() : null;
    return new UserPageResponse(page.stream().map(this::toResponse).toList(), nextCursor);
  }

  /**
   * 自分のプロフィールを更新する（F04）. 対象は常にログイン中のユーザー自身.
   *
   * <p>アイコン（avatarKey）は、自分が POST /images（purpose=avatar）でアップロードした画像だけを指定できる（F12）.
   * アイコンを変更・既定に戻したら、古いアイコンはコミット後に S3 から削除する.
   *
   * @throws BadRequestException 入力の検証エラー
   */
  @Transactional
  public UserResponse updateMe(long userId, UpdateProfileRequest request) {
    String displayName = request.displayName();
    String bio = request.bio();
    if (displayName.isEmpty()) {
      throw BadRequestException.field("displayName", "表示名を入力してください");
    }
    // 絵文字などのサロゲートペアも 1 文字として数える（画面の文字数カウンタと合わせる）
    if (codePoints(displayName) > MAX_DISPLAY_NAME_LENGTH) {
      throw BadRequestException.field(
          "displayName", "表示名は" + MAX_DISPLAY_NAME_LENGTH + "文字以内で入力してください");
    }
    if (codePoints(bio) > MAX_BIO_LENGTH) {
      throw BadRequestException.field(
          "bio", "自己紹介は" + MAX_BIO_LENGTH + "文字以内で入力してください");
    }
    String avatarKey = request.avatarKey();
    boolean removeAvatar = request.shouldRemoveAvatar();
    if (avatarKey != null
        && (removeAvatar || !uploadMapper.existsAvatar(userId, avatarKey))) {
      throw BadRequestException.field("avatarKey", "画像が不正です");
    }

    // 同時に更新されても古いアイコンを確実に消せるよう、行をロックしてから読む
    String oldAvatarKey = userMapper.findAvatarKeyForUpdate(userId);
    int updated = userMapper.updateProfile(
        userId, displayName, bio.isEmpty() ? null : bio, avatarKey, removeAvatar);
    if (updated == 0) {
      // トークンは有効だがユーザーが削除されている
      throw new UnauthenticatedException();
    }
    boolean avatarReplaced = removeAvatar || (avatarKey != null && !avatarKey.equals(oldAvatarKey));
    if (oldAvatarKey != null && avatarReplaced) {
      uploadMapper.deleteByKeys(List.of(oldAvatarKey));
      imageStorage.deleteAfterCommit(List.of(oldAvatarKey));
    }
    return toResponse(userMapper.findProfileById(userId, userId).orElseThrow());
  }

  private UserResponse toResponse(UserProfile user) {
    return UserResponse.from(user, imageStorage.presignedUrl(user.getAvatarKey()));
  }

  private long requireUserId(String handle) {
    return userMapper.findIdByHandle(handle).orElseThrow(NotFoundException::user);
  }

  private static int codePoints(String s) {
    return s.codePointCount(0, s.length());
  }

  /** 検索語の正規化: 前後の空白を除き、先頭の @ を 1 つ取り除く（@tanaka と tanaka は同じ）. */
  static String normalizeSearchTerm(String q) {
    String term = q == null ? "" : q.strip();
    return term.startsWith("@") ? term.substring(1).strip() : term;
  }

  /** LIKE のワイルドカード（% _）とエスケープ文字（\）をリテラルとして扱うためにエスケープする. */
  static String escapeLike(String s) {
    return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  /** フォロー一覧の取得処理（カーソル位置と件数を受け取る）. */
  @FunctionalInterface
  private interface FollowQuery {
    List<UserProfile> find(LocalDateTime cursorCreatedAt, Long cursorUserId, int limit);
  }

  /** フォロー一覧の 1 ページ. カーソルは (フォロー日時, ユーザー id). */
  private UserPageResponse toPage(String cursor, FollowQuery query) {
    PostCursor after = cursor == null ? null : PostCursor.decode(cursor);
    List<UserProfile> rows = query.find(
        after == null ? null : after.createdAt(),
        after == null ? null : after.id(),
        PAGE_SIZE + 1);

    boolean hasNext = rows.size() > PAGE_SIZE;
    List<UserProfile> page = hasNext ? rows.subList(0, PAGE_SIZE) : rows;
    String nextCursor = null;
    if (hasNext) {
      UserProfile last = page.getLast();
      nextCursor = new PostCursor(last.getFollowedAt(), last.getId()).encode();
    }
    return new UserPageResponse(page.stream().map(this::toResponse).toList(), nextCursor);
  }
}
