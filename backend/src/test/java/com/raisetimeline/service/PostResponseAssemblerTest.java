package com.raisetimeline.service;

import static com.raisetimeline.service.Fixtures.BASE;
import static com.raisetimeline.service.Fixtures.postWithAuthor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.dto.PostResponse;
import com.raisetimeline.entity.PostImage;
import com.raisetimeline.entity.PostWithAuthor;
import com.raisetimeline.mapper.PostMapper;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * PostResponseAssembler の単体テスト. 添付画像は表示する投稿の分を 1 回でまとめて取得する（N+1 対策）.
 */
@ExtendWith(MockitoExtension.class)
class PostResponseAssemblerTest {

  @Mock
  private PostMapper postMapper;
  @Mock
  private ImageStorage imageStorage;
  @InjectMocks
  private PostResponseAssembler assembler;

  @Test
  void 投稿がなければSQLを発行せず空() {
    assertThat(assembler.toResponses(List.of())).isEmpty();

    verifyNoInteractions(postMapper, imageStorage);
  }

  @Test
  void 何件あっても画像は1回の取得で投稿ごとに振り分け_並び順は元のまま() {
    PostWithAuthor p3 = postWithAuthor(3, BASE.plusMinutes(2));
    PostWithAuthor p2 = postWithAuthor(2, BASE.plusMinutes(1));
    PostWithAuthor p1 = postWithAuthor(1, BASE);
    when(postMapper.findImagesByPostIds(List.of(3L, 2L, 1L))).thenReturn(List.of(
        image(1, "a", 0), image(1, "b", 1), image(3, "c", 0)));
    when(imageStorage.presignedUrl(anyString()))
        .thenAnswer(invocation -> "https://signed/" + invocation.getArgument(0));

    List<PostResponse> responses = assembler.toResponses(List.of(p3, p2, p1));

    verify(postMapper, times(1)).findImagesByPostIds(List.of(3L, 2L, 1L));
    assertThat(responses).extracting(PostResponse::id).containsExactly(3L, 2L, 1L);
    assertThat(responses.get(0).images()).extracting(PostResponse.Image::url)
        .containsExactly("https://signed/c");
    assertThat(responses.get(1).images()).isEmpty();
    assertThat(responses.get(2).images())
        .extracting(PostResponse.Image::url, PostResponse.Image::sortOrder)
        .containsExactly(tuple("https://signed/a", 0), tuple("https://signed/b", 1));
  }

  @Test
  void 投稿者のアイコンを署名付きURLにし_日時はUTCとして返す() {
    PostWithAuthor post = postWithAuthor(1, BASE);
    post.setAuthorAvatarKey("avatars/1/a.png");
    post.setLikeCount(5);
    post.setCommentCount(2);
    post.setLikedByMe(true);
    when(postMapper.findImagesByPostIds(List.of(1L))).thenReturn(List.of());
    when(imageStorage.presignedUrl("avatars/1/a.png")).thenReturn("https://signed/avatar");

    PostResponse response = assembler.toResponse(post);

    assertThat(response.author().handle()).isEqualTo("alice");
    assertThat(response.author().avatarUrl()).isEqualTo("https://signed/avatar");
    assertThat(response.createdAt()).isEqualTo(Instant.parse("2026-11-01T12:00:00Z"));
    assertThat(response.likeCount()).isEqualTo(5);
    assertThat(response.commentCount()).isEqualTo(2);
    assertThat(response.likedByMe()).isTrue();
    assertThat(response.edited()).isFalse();
  }

  @Test
  void 更新日時が作成日時より新しければ編集済み() {
    PostWithAuthor post = postWithAuthor(1, BASE);
    post.setUpdatedAt(BASE.plusNanos(1000));
    when(postMapper.findImagesByPostIds(List.of(1L))).thenReturn(List.of());

    assertThat(assembler.toResponse(post).edited()).isTrue();
  }

  private static PostImage image(long postId, String key, int sortOrder) {
    PostImage image = new PostImage();
    image.setPostId(postId);
    image.setImageKey(key);
    image.setSortOrder(sortOrder);
    return image;
  }
}
