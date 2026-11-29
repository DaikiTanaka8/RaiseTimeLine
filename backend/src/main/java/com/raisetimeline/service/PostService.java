package com.raisetimeline.service;

import com.raisetimeline.dto.CreatePostRequest;
import com.raisetimeline.dto.PostPageResponse;
import com.raisetimeline.dto.PostResponse;
import com.raisetimeline.entity.Post;
import com.raisetimeline.entity.PostWithAuthor;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.mapper.PostMapper;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 投稿作成（F05）・タイムライン（F07）・投稿詳細（F08）.
 *
 * <p>閲覧数・インプレッションは数えない. タイムラインや新着件数を取得しても閲覧記録は残さない.
 */
@Service
public class PostService {

  /** 本文の最大文字数（R01）. */
  static final int MAX_BODY_LENGTH = 280;
  /** 1 投稿の画像の最大枚数（R02）. */
  static final int MAX_IMAGES = 4;
  /** 1 ページの件数（R14）. */
  static final int PAGE_SIZE = 20;
  /** 新着件数を数える上限. */
  static final int MAX_NEW_COUNT = 100;

  private final PostMapper postMapper;

  public PostService(PostMapper postMapper) {
    this.postMapper = postMapper;
  }

  /**
   * 投稿する. 本文か画像のどちらかは必須（R02）.
   *
   * <p>画像（F12）は未実装で、アップロード済みの画像キーが存在しないため、画像キーの指定はすべて不正として扱う.
   * F12 の実装時に「自分がアップロードしたキーか」の確認と post_images への登録に置き換える.
   *
   * @throws BadRequestException 本文・画像の検証エラー
   */
  @Transactional
  public PostResponse create(long userId, CreatePostRequest request) {
    String body = request.body();
    List<String> imageKeys = request.imageKeys();
    if (body.isEmpty() && imageKeys.isEmpty()) {
      throw BadRequestException.field("body", "本文か画像を入力してください");
    }
    // 絵文字などのサロゲートペアも 1 文字として数える（画面の文字数カウンタと合わせる）
    if (body.codePointCount(0, body.length()) > MAX_BODY_LENGTH) {
      throw BadRequestException.field("body", MAX_BODY_LENGTH + "文字以内で入力してください");
    }
    if (imageKeys.size() > MAX_IMAGES) {
      throw BadRequestException.field("imageKeys", "画像は" + MAX_IMAGES + "枚までです");
    }
    if (!imageKeys.isEmpty()) {
      throw BadRequestException.field("imageKeys", "画像が不正です");
    }

    Post post = new Post();
    post.setUserId(userId);
    post.setBody(body);
    postMapper.insert(post);
    return PostResponse.from(postMapper.findByIdWithAuthor(post.getId(), userId).orElseThrow());
  }

  /**
   * 投稿 1 件（F08）. 閲覧記録は残さない.
   *
   * @throws NotFoundException 投稿が存在しない
   */
  @Transactional(readOnly = true)
  public PostResponse getPost(long viewerId, long postId) {
    return postMapper.findByIdWithAuthor(postId, viewerId)
        .map(PostResponse::from)
        .orElseThrow(NotFoundException::post);
  }

  /**
   * タイムラインの 1 ページ（20 件）を新しい順に取得する.
   *
   * @param cursor 前のページの nextCursor. null なら先頭から
   * @throws BadRequestException cursor が正しくない
   */
  @Transactional(readOnly = true)
  public PostPageResponse getTimeline(long viewerId, TimelineTab tab, String cursor) {
    PostCursor after = cursor == null ? null : PostCursor.decode(cursor);
    // 1 件多く取得して、次のページがあるかを判定する
    List<PostWithAuthor> rows = postMapper.findTimeline(
        viewerId,
        tab.isFollowing(),
        after == null ? null : after.createdAt(),
        after == null ? null : after.id(),
        PAGE_SIZE + 1);

    boolean hasNext = rows.size() > PAGE_SIZE;
    List<PostWithAuthor> page = hasNext ? rows.subList(0, PAGE_SIZE) : rows;
    String nextCursor = hasNext ? PostCursor.of(page.getLast()).encode() : null;
    String newestCursor = after == null && !page.isEmpty()
        ? PostCursor.of(page.getFirst()).encode()
        : null;
    return new PostPageResponse(
        page.stream().map(PostResponse::from).toList(), nextCursor, newestCursor);
  }

  /**
   * since より新しい、自分以外の投稿の件数を返す（最大 100）. 自分の投稿は投稿時に画面へ追加済みのため数えない.
   *
   * @param since タイムラインの newestCursor. null なら全件が対象
   * @throws BadRequestException since が正しくない
   */
  @Transactional(readOnly = true)
  public int countNew(long viewerId, TimelineTab tab, String since) {
    PostCursor from = since == null ? null : PostCursor.decode(since);
    return postMapper.countNewer(
        viewerId,
        tab.isFollowing(),
        from == null ? null : from.createdAt(),
        from == null ? null : from.id(),
        MAX_NEW_COUNT);
  }
}
