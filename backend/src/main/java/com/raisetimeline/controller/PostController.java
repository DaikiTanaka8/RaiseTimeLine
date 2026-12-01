package com.raisetimeline.controller;

import com.raisetimeline.config.ApiErrorResponse;
import com.raisetimeline.config.OpenApiConfig;
import com.raisetimeline.dto.CreatePostRequest;
import com.raisetimeline.dto.NewPostsCountResponse;
import com.raisetimeline.dto.PostPageResponse;
import com.raisetimeline.dto.PostResponse;
import com.raisetimeline.dto.UpdatePostRequest;
import com.raisetimeline.security.AuthUser;
import com.raisetimeline.service.PostService;
import com.raisetimeline.service.TimelineTab;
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
 * 投稿 API（F05 投稿作成・F06 投稿編集削除・F07 タイムライン・F08 投稿詳細）.
 * 投稿者はリクエストではなくログイン情報から決め、編集・削除は本人のみ.
 */
@RestController
@RequestMapping("/api/posts")
@Tag(name = OpenApiConfig.TAG_POST)
public class PostController {

  private final PostService postService;

  public PostController(PostService postService) {
    this.postService = postService;
  }

  /**
   * タイムライン（新しい順・1 回 20 件）.
   *
   * @param tab all（全員の投稿. 既定）または following（自分とフォロー中の人の投稿）
   * @param cursor 続きを取得するときに、前の応答の nextCursor を渡す. 未指定は先頭から
   */
  @ApiErrorResponse(status = 400, description = "tab・cursor が正しくない")
  @GetMapping
  public PostPageResponse timeline(
      @AuthenticationPrincipal AuthUser authUser,
      @RequestParam(defaultValue = "all") String tab,
      @RequestParam(required = false) String cursor) {
    return postService.getTimeline(authUser.id(), TimelineTab.parse(tab), cursor);
  }

  /**
   * 新着件数. 画面は 30 秒ごとに呼び、1 件以上なら「新しい投稿」バナーを出す.
   *
   * @param tab タイムラインと同じ（all・following）
   * @param since タイムラインの応答の newestCursor. これより新しい自分以外の投稿を数える. 未指定なら全件が対象
   */
  @ApiErrorResponse(status = 400, description = "tab・since が正しくない")
  @GetMapping("/new-count")
  public NewPostsCountResponse newCount(
      @AuthenticationPrincipal AuthUser authUser,
      @RequestParam(defaultValue = "all") String tab,
      @RequestParam(required = false) String since) {
    return new NewPostsCountResponse(
        postService.countNew(authUser.id(), TimelineTab.parse(tab), since));
  }

  /** 投稿詳細. */
  @ApiErrorResponse(status = 404, description = "投稿が存在しない（ID が数値でない場合も含む）")
  @GetMapping("/{id}")
  public PostResponse get(@AuthenticationPrincipal AuthUser authUser, @PathVariable long id) {
    return postService.getPost(authUser.id(), id);
  }

  /**
   * 投稿作成. imageKeys は POST /api/images（purpose=post）で受け取った未使用のキー
   * （0〜4 件. 配列の順が表示順）.
   */
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public PostResponse create(
      @AuthenticationPrincipal AuthUser authUser, @RequestBody CreatePostRequest request) {
    return postService.create(authUser.id(), request);
  }

  /** 投稿編集（本人のみ・本文のみ）. 本文が変わらなければ edited は変わらない. */
  @ApiErrorResponse(status = 403, description = "本人の投稿ではない")
  @ApiErrorResponse(status = 404, description = "投稿が存在しない")
  @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public PostResponse update(
      @AuthenticationPrincipal AuthUser authUser,
      @PathVariable long id,
      @RequestBody UpdatePostRequest request) {
    return postService.update(authUser.id(), id, request);
  }

  /** 投稿削除（本人のみ）. 画像・コメント・いいねも削除する. */
  @ApiErrorResponse(status = 403, description = "本人の投稿ではない")
  @ApiErrorResponse(status = 404, description = "投稿が存在しない")
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@AuthenticationPrincipal AuthUser authUser, @PathVariable long id) {
    postService.delete(authUser.id(), id);
  }
}
