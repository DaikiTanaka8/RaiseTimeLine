package com.raisetimeline.controller;

import com.raisetimeline.dto.FollowResponse;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.FollowService;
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
public class FollowController {

  private final FollowService followService;

  public FollowController(FollowService followService) {
    this.followService = followService;
  }

  /** フォロー. ボディは空の {}（他サイトのフォームから送られないよう JSON 限定にする. CSRF 対策）. */
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public FollowResponse follow(
      @AuthenticationPrincipal AuthUser authUser, @PathVariable String handle) {
    return followService.follow(authUser.id(), handle);
  }

  /** フォロー解除. */
  @DeleteMapping
  public FollowResponse unfollow(
      @AuthenticationPrincipal AuthUser authUser, @PathVariable String handle) {
    return followService.unfollow(authUser.id(), handle);
  }
}
