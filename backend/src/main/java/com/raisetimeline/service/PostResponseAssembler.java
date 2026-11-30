package com.raisetimeline.service;

import com.raisetimeline.dto.PostResponse;
import com.raisetimeline.entity.PostImage;
import com.raisetimeline.entity.PostWithAuthor;
import com.raisetimeline.mapper.PostMapper;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 投稿の応答を作る. 添付画像は表示する投稿の分を 1 回の SQL でまとめて取得し（N+1 対策）、
 * 画像・アイコンは署名付き URL に変換する（F12）.
 */
@Component
public class PostResponseAssembler {

  private final PostMapper postMapper;
  private final ImageStorage imageStorage;

  public PostResponseAssembler(PostMapper postMapper, ImageStorage imageStorage) {
    this.postMapper = postMapper;
    this.imageStorage = imageStorage;
  }

  public PostResponse toResponse(PostWithAuthor post) {
    return toResponses(List.of(post)).getFirst();
  }

  /** 並び順は posts のまま. */
  public List<PostResponse> toResponses(List<PostWithAuthor> posts) {
    if (posts.isEmpty()) {
      return List.of();
    }
    List<Long> postIds = posts.stream().map(PostWithAuthor::getId).toList();
    // SQL で投稿 ID・表示順に並べてあるので、グループ内の順もそのまま表示順になる
    Map<Long, List<PostResponse.Image>> imagesByPost = postMapper.findImagesByPostIds(postIds)
        .stream()
        .collect(Collectors.groupingBy(
            PostImage::getPostId,
            Collectors.mapping(this::toImage, Collectors.toList())));
    return posts.stream()
        .map(post -> PostResponse.from(
            post,
            imagesByPost.getOrDefault(post.getId(), List.of()),
            imageStorage.presignedUrl(post.getAuthorAvatarKey())))
        .toList();
  }

  private PostResponse.Image toImage(PostImage image) {
    return new PostResponse.Image(
        imageStorage.presignedUrl(image.getImageKey()), image.getSortOrder());
  }
}
