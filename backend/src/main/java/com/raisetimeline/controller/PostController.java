package com.raisetimeline.controller;

import com.raisetimeline.dto.CreatePostRequest;
import com.raisetimeline.dto.NewPostsCountResponse;
import com.raisetimeline.dto.PostPageResponse;
import com.raisetimeline.dto.PostResponse;
import com.raisetimeline.dto.UpdatePostRequest;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.PostService;
import com.raisetimeline.service.TimelineTab;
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
 * 投稿 API（F05 投稿作成・F06 投稿編集削除・F07 タイムライン・F08 投稿詳細）.
 * 投稿者はリクエストではなくログイン情報から決め、編集・削除は本人のみ.
 */
@RestController
@RequestMapping("/api/posts")
public class PostController {

  private final PostService postService;

  public PostController(PostService postService) {
    this.postService = postService;
  }

  /** タイムライン. tab は all（既定）または following. */
  @GetMapping
  public PostPageResponse timeline(
      @AuthenticationPrincipal AuthUser authUser,
      @RequestParam(defaultValue = "all") String tab,
      @RequestParam(required = false) String cursor) {
    return postService.getTimeline(authUser.id(), TimelineTab.parse(tab), cursor);
  }

  /** 新着件数. since はタイムラインの newestCursor. */
  @GetMapping("/new-count")
  public NewPostsCountResponse newCount(
      @AuthenticationPrincipal AuthUser authUser,
      @RequestParam(defaultValue = "all") String tab,
      @RequestParam(required = false) String since) {
    return new NewPostsCountResponse(
        postService.countNew(authUser.id(), TimelineTab.parse(tab), since));
  }

  /** 投稿詳細. */
  @GetMapping("/{id}")
  public PostResponse get(@AuthenticationPrincipal AuthUser authUser, @PathVariable long id) {
    return postService.getPost(authUser.id(), id);
  }

  /** 投稿作成. */
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public PostResponse create(
      @AuthenticationPrincipal AuthUser authUser, @RequestBody CreatePostRequest request) {
    return postService.create(authUser.id(), request);
  }

  /** 投稿編集（本人のみ. 本文のみ）. */
  @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public PostResponse update(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable long id,
      @RequestBody UpdatePostRequest request) {
    return postService.update(authUser.id(), id, request);
  }

  /** 投稿削除（本人のみ）. */
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@AuthenticationPrincipal AuthUser authUser, @PathVariable long id) {
    postService.delete(authUser.id(), id);
  }
}
