package com.raisetimeline.controller;

import com.raisetimeline.config.ApiErrorResponse;
import com.raisetimeline.config.OpenApiConfig;
import com.raisetimeline.dto.CommentPageResponse;
import com.raisetimeline.dto.CommentRequest;
import com.raisetimeline.dto.CommentResponse;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.CommentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * コメント API（F08 一覧・F09 投稿・F10 編集削除）. コメントした人はリクエストではなくログイン情報から決める.
 */
@RestController
@RequestMapping("/api")
@Tag(name = OpenApiConfig.TAG_COMMENT)
public class CommentController {

  private final CommentService commentService;

  public CommentController(CommentService commentService) {
    this.commentService = commentService;
  }

  /**
   * コメント一覧（古い順・1 回 20 件）.
   *
   * @param postId 投稿の ID
   * @param cursor 続きを取得するときに、前の応答の nextCursor を渡す. 未指定は先頭から
   */
  @ApiErrorResponse(status = 400, description = "cursor が正しくない")
  @ApiErrorResponse(status = 404, description = "投稿が存在しない")
  @GetMapping("/posts/{postId}/comments")
  public CommentPageResponse list(
      @PathVariable long postId, @RequestParam(required = false) String cursor) {
    return commentService.list(postId, cursor);
  }

  /**
   * コメント投稿. コメントした人はログイン中のユーザー.
   *
   * @param postId 投稿の ID
   */
  @ApiErrorResponse(status = 404, description = "投稿が存在しない")
  @PostMapping(path = "/posts/{postId}/comments", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public CommentResponse create(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable long postId,
      @RequestBody CommentRequest request) {
    return commentService.create(authUser.id(), postId, request);
  }

  /** コメント編集（本人のみ）. 本文が変わらなければ edited は変わらない. */
  @ApiErrorResponse(status = 403, description = "本人のコメントではない")
  @ApiErrorResponse(status = 404, description = "コメントが存在しない")
  @PutMapping(path = "/comments/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public CommentResponse update(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable long id,
      @RequestBody CommentRequest request) {
    return commentService.update(authUser.id(), id, request);
  }

  /** コメント削除（本人のみ）. 投稿者でも他人のコメントは削除できない. */
  @ApiErrorResponse(status = 403, description = "本人のコメントではない")
  @ApiErrorResponse(status = 404, description = "コメントが存在しない")
  @DeleteMapping("/comments/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@AuthenticationPrincipal AuthUser authUser, @PathVariable long id) {
    commentService.delete(authUser.id(), id);
  }
}
