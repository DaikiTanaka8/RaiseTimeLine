package com.raisetimeline.controller;

import com.raisetimeline.dto.CommentPageResponse;
import com.raisetimeline.dto.CommentRequest;
import com.raisetimeline.dto.CommentResponse;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.CommentService;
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
public class CommentController {

  private final CommentService commentService;

  public CommentController(CommentService commentService) {
    this.commentService = commentService;
  }

  /** コメント一覧（古い順）. */
  @GetMapping("/posts/{postId}/comments")
  public CommentPageResponse list(
      @PathVariable long postId, @RequestParam(required = false) String cursor) {
    return commentService.list(postId, cursor);
  }

  /** コメント投稿. */
  @PostMapping(path = "/posts/{postId}/comments", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public CommentResponse create(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable long postId,
      @RequestBody CommentRequest request) {
    return commentService.create(authUser.id(), postId, request);
  }

  /** コメント編集（本人のみ）. */
  @PutMapping(path = "/comments/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public CommentResponse update(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable long id,
      @RequestBody CommentRequest request) {
    return commentService.update(authUser.id(), id, request);
  }

  /** コメント削除（本人のみ）. */
  @DeleteMapping("/comments/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@AuthenticationPrincipal AuthUser authUser, @PathVariable long id) {
    commentService.delete(authUser.id(), id);
  }
}
