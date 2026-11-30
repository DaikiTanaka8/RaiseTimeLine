package com.raisetimeline.service;

import com.raisetimeline.dto.CommentPageResponse;
import com.raisetimeline.dto.CommentRequest;
import com.raisetimeline.dto.CommentResponse;
import com.raisetimeline.entity.Comment;
import com.raisetimeline.entity.CommentWithAuthor;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.ForbiddenException;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.mapper.CommentMapper;
import com.raisetimeline.mapper.PostMapper;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * コメントの一覧・投稿（F08・F09）と編集・削除（F10）.
 *
 * <p>投稿者本人だけでなく第三者もコメントできる. 編集・削除はコメントした本人のみ（投稿者でも他人のコメントは不可. R07）.
 */
@Service
public class CommentService {

  /** 本文の最大文字数（R03）. */
  static final int MAX_BODY_LENGTH = 140;
  /** 1 ページの件数（R14）. */
  static final int PAGE_SIZE = 20;

  private final CommentMapper commentMapper;
  private final PostMapper postMapper;
  private final ImageStorage imageStorage;

  public CommentService(
      CommentMapper commentMapper, PostMapper postMapper, ImageStorage imageStorage) {
    this.commentMapper = commentMapper;
    this.postMapper = postMapper;
    this.imageStorage = imageStorage;
  }

  /**
   * 投稿のコメントを古い順に 20 件取得する.
   *
   * @param cursor 前のページの nextCursor. null なら先頭から
   * @throws NotFoundException 投稿が存在しない
   * @throws BadRequestException cursor が正しくない
   */
  @Transactional(readOnly = true)
  public CommentPageResponse list(long postId, String cursor) {
    PostCursor after = cursor == null ? null : PostCursor.decode(cursor);
    requirePost(postId);
    // 1 件多く取得して、次のページがあるかを判定する
    List<CommentWithAuthor> rows = commentMapper.findByPostId(
        postId,
        after == null ? null : after.createdAt(),
        after == null ? null : after.id(),
        PAGE_SIZE + 1);

    boolean hasNext = rows.size() > PAGE_SIZE;
    List<CommentWithAuthor> page = hasNext ? rows.subList(0, PAGE_SIZE) : rows;
    String nextCursor = null;
    if (hasNext) {
      CommentWithAuthor last = page.getLast();
      nextCursor = new PostCursor(last.getCreatedAt(), last.getId()).encode();
    }
    return new CommentPageResponse(page.stream().map(this::toResponse).toList(), nextCursor);
  }

  /**
   * コメントする. コメントした人はログイン中のユーザー.
   *
   * @throws BadRequestException 本文が空・141 文字以上
   * @throws NotFoundException 投稿が存在しない
   */
  @Transactional
  public CommentResponse create(long userId, long postId, CommentRequest request) {
    validateBody(request.body());
    requirePost(postId);

    Comment comment = new Comment();
    comment.setPostId(postId);
    comment.setUserId(userId);
    comment.setBody(request.body());
    commentMapper.insert(comment);
    return toResponse(commentMapper.findByIdWithAuthor(comment.getId()).orElseThrow());
  }

  /**
   * 自分のコメントを編集する. 本文が変わらなければ更新しない（「編集済み」にしない）.
   *
   * @throws NotFoundException コメントが存在しない
   * @throws ForbiddenException 本人ではない
   * @throws BadRequestException 本文が空・141 文字以上
   */
  @Transactional
  public CommentResponse update(long userId, long commentId, CommentRequest request) {
    Comment comment = requireOwnComment(userId, commentId);
    validateBody(request.body());
    if (!comment.getBody().equals(request.body())) {
      commentMapper.updateBody(commentId, request.body());
    }
    return toResponse(commentMapper.findByIdWithAuthor(commentId).orElseThrow());
  }

  /**
   * 自分のコメントを削除する.
   *
   * @throws NotFoundException コメントが存在しない
   * @throws ForbiddenException 本人ではない
   */
  @Transactional
  public void delete(long userId, long commentId) {
    requireOwnComment(userId, commentId);
    commentMapper.delete(commentId);
  }

  private void validateBody(String body) {
    if (body.isEmpty()) {
      throw BadRequestException.field("body", "コメントを入力してください");
    }
    // 絵文字などのサロゲートペアも 1 文字として数える（画面の文字数カウンタと合わせる）
    if (body.codePointCount(0, body.length()) > MAX_BODY_LENGTH) {
      throw BadRequestException.field("body", MAX_BODY_LENGTH + "文字以内で入力してください");
    }
  }

  private void requirePost(long postId) {
    if (!postMapper.existsById(postId)) {
      throw NotFoundException.post();
    }
  }

  /** 存在しなければ 404、本人でなければ 403. user_id はログイン情報と照合する. */
  private Comment requireOwnComment(long userId, long commentId) {
    Comment comment = commentMapper.findById(commentId).orElseThrow(NotFoundException::comment);
    if (comment.getUserId() != userId) {
      throw new ForbiddenException();
    }
    return comment;
  }

  private CommentResponse toResponse(CommentWithAuthor comment) {
    return CommentResponse.from(comment, imageStorage.presignedUrl(comment.getAuthorAvatarKey()));
  }
}
