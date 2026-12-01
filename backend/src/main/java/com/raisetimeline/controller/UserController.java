package com.raisetimeline.controller;

import com.raisetimeline.dto.PostPageResponse;
import com.raisetimeline.dto.UpdateProfileRequest;
import com.raisetimeline.dto.UserPageResponse;
import com.raisetimeline.dto.UserResponse;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.UserService;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ユーザー API（F03 プロフィール表示・F04 プロフィール編集・F14 フォロー／フォロワー一覧・F15 ユーザー検索）.
 * 応答にメールアドレスは含めない. 更新の対象はリクエストではなくログイン情報から決める.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

  private final UserService userService;

  public UserController(UserService userService) {
    this.userService = userService;
  }

  /** 自分のプロフィールを更新する. 他人のプロフィールを更新する API はない. */
  @PutMapping(path = "/me", consumes = MediaType.APPLICATION_JSON_VALUE)
  public UserResponse updateMe(
      @AuthenticationPrincipal AuthUser authUser, @RequestBody UpdateProfileRequest request) {
    return userService.updateMe(authUser.id(), request);
  }

  /**
   * ユーザー検索（F15）. q が空なら新しく参加したユーザー.
   * 固定パスなので /{handle} より優先される（handle の search は登録時に予約語として拒否する）.
   */
  @GetMapping("/search")
  public UserPageResponse search(
      @AuthenticationPrincipal AuthUser authUser,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String cursor) {
    return userService.search(authUser.id(), q, cursor);
  }

  /** プロフィール. */
  @GetMapping("/{handle}")
  public UserResponse get(@AuthenticationPrincipal AuthUser authUser, @PathVariable String handle) {
    return userService.getProfile(authUser.id(), handle);
  }

  /** そのユーザーの投稿一覧（新しい順）. */
  @GetMapping("/{handle}/posts")
  public PostPageResponse posts(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable String handle,
      @RequestParam(required = false) String cursor) {
    return userService.getPosts(authUser.id(), handle, cursor);
  }

  /** フォロー中一覧（フォロー日時の新しい順）. */
  @GetMapping("/{handle}/following")
  public UserPageResponse following(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable String handle,
      @RequestParam(required = false) String cursor) {
    return userService.getFollowing(authUser.id(), handle, cursor);
  }

  /** フォロワー一覧（フォロー日時の新しい順）. */
  @GetMapping("/{handle}/followers")
  public UserPageResponse followers(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable String handle,
      @RequestParam(required = false) String cursor) {
    return userService.getFollowers(authUser.id(), handle, cursor);
  }
}
