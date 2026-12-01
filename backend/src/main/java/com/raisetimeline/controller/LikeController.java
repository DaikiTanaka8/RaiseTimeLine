package com.raisetimeline.controller;

import com.raisetimeline.config.ApiErrorResponse;
import com.raisetimeline.config.OpenApiConfig;
import com.raisetimeline.dto.LikeResponse;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.LikeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * いいね API（F11）. いいねするユーザーはログイン情報から決める（ボディは使わない）.
 */
@RestController
@RequestMapping("/api/posts/{postId}/like")
@Tag(name = OpenApiConfig.TAG_LIKE)
public class LikeController {

  private final LikeService likeService;

  public LikeController(LikeService likeService) {
    this.likeService = likeService;
  }

  /**
   * いいね. すでにいいね済みでも 200（冪等. 件数は増えない）.
   * ボディは空の {}（他サイトのフォームから送られないよう JSON 限定にする. CSRF 対策）.
   *
   * @param postId 投稿の ID
   */
  @ApiErrorResponse(status = 404, description = "投稿が存在しない")
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public LikeResponse like(@AuthenticationPrincipal AuthUser authUser, @PathVariable long postId) {
    return likeService.like(authUser.id(), postId);
  }

  /**
   * いいね解除. いいねしていなくても 200（冪等）.
   *
   * @param postId 投稿の ID
   */
  @ApiErrorResponse(status = 404, description = "投稿が存在しない")
  @DeleteMapping
  public LikeResponse unlike(@AuthenticationPrincipal AuthUser authUser, @PathVariable long postId) {
    return likeService.unlike(authUser.id(), postId);
  }
}
