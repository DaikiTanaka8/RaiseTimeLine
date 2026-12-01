package com.raisetimeline.controller;

import com.raisetimeline.config.ApiErrorResponse;
import com.raisetimeline.config.OpenApiConfig;
import com.raisetimeline.dto.FollowResponse;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.FollowService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * フォロー API（F13）. フォローする側はログイン情報から決める（ボディは使わない）.
 */
@RestController
@RequestMapping("/api/users/{handle}/follow")
@Tag(name = OpenApiConfig.TAG_FOLLOW)
public class FollowController {

  private final FollowService followService;

  public FollowController(FollowService followService) {
    this.followService = followService;
  }

  /**
   * フォロー. すでにフォロー済みでも 200（冪等. 件数は増えない）.
   * ボディは空の {}（他サイトのフォームから送られないよう JSON 限定にする. CSRF 対策）.
   *
   * @param handle フォローするユーザーの ID（大文字小文字を区別しない）
   */
  @ApiErrorResponse(status = 400, description = "自分自身を指定した")
  @ApiErrorResponse(status = 404, description = "ユーザーが存在しない")
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public FollowResponse follow(
      @AuthenticationPrincipal AuthUser authUser, @PathVariable String handle) {
    return followService.follow(authUser.id(), handle);
  }

  /**
   * フォロー解除. フォローしていなくても 200（冪等）.
   *
   * @param handle フォローを解除するユーザーの ID（大文字小文字を区別しない）
   */
  @ApiErrorResponse(status = 400, description = "自分自身を指定した")
  @ApiErrorResponse(status = 404, description = "ユーザーが存在しない")
  @DeleteMapping
  public FollowResponse unfollow(
      @AuthenticationPrincipal AuthUser authUser, @PathVariable String handle) {
    return followService.unfollow(authUser.id(), handle);
  }
}
