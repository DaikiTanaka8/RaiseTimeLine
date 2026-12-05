package com.raisetimeline.service;

import static com.raisetimeline.service.Fixtures.BASE;
import static com.raisetimeline.service.Fixtures.post;
import static com.raisetimeline.service.Fixtures.postWithAuthor;
import static com.raisetimeline.service.Fixtures.posts;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.dto.CreatePostRequest;
import com.raisetimeline.dto.PostPageResponse;
import com.raisetimeline.dto.PostResponse;
import com.raisetimeline.dto.UpdatePostRequest;
import com.raisetimeline.entity.Post;
import com.raisetimeline.entity.PostWithAuthor;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.ForbiddenException;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.mapper.PostMapper;
import com.raisetimeline.mapper.UploadMapper;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * PostService の単体テスト（F05〜F08）. Mapper・S3 はモックにし、分岐をすべて通す（分岐網羅）.
 *
 * <p>投稿作成の入力はデシジョンテーブルで整理する.
 * <pre>
 * | 本文       | 画像   | 結果                          |
 * |------------|--------|-------------------------------|
 * | 空         | 0 枚   | 400 body（本文か画像が必須）  |
 * | 空         | 1〜4枚 | 201                           |
 * | 1〜280文字 | 0〜4枚 | 201                           |
 * | 281文字〜  | -      | 400 body                      |
 * | -          | 5枚〜  | 400 imageKeys                 |
 * | -          | 重複・他人・使用済み | 400 imageKeys（画像が不正）|
 * </pre>
 */
@ExtendWith(MockitoExtension.class)
class PostServiceTest {

  private static final long ALICE = 1;
  private static final long BOB = 2;
  private static final long POST_ID = 10;

  @Mock
  private PostMapper postMapper;
  @Mock
  private UploadMapper uploadMapper;
  @Mock
  private ImageStorage imageStorage;
  @Mock
  private PostResponseAssembler assembler;
  @InjectMocks
  private PostService postService;

  @Nested
  class 投稿作成 {

    @Test
    void 本文だけなら投稿を登録し_画像の確認はしない() {
      PostResponse expected = stubCreatedPost();

      PostResponse actual = postService.create(ALICE, new CreatePostRequest("こんにちは", null));

      assertThat(actual).isSameAs(expected);
      ArgumentCaptor<Post> captor = ArgumentCaptor.forClass(Post.class);
      verify(postMapper).insert(captor.capture());
      assertThat(captor.getValue().getUserId()).isEqualTo(ALICE);
      assertThat(captor.getValue().getBody()).isEqualTo("こんにちは");
      verify(postMapper, never()).insertImages(anyLong(), anyList());
      verifyNoInteractions(uploadMapper);
    }

    @Test
    void 本文が空で画像もなければ400で何も登録しない() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> postService.create(ALICE, new CreatePostRequest("   ", List.of())));

      assertField(e, "body", "本文か画像を入力してください");
      verifyNoInteractions(postMapper, uploadMapper);
    }

    @Test
    void 本文が空でも画像があれば投稿でき_画像は指定した順に登録する() {
      List<String> keys = List.of("k2", "k1");
      when(uploadMapper.countAttachablePostImages(ALICE, keys)).thenReturn(2);
      stubCreatedPost();

      postService.create(ALICE, new CreatePostRequest("", keys));

      verify(postMapper).insertImages(POST_ID, keys);
    }

    @ParameterizedTest(name = "{0} を 280 文字")
    @ValueSource(strings = {"a", "あ", "😀"})
    void 本文は280文字までなら投稿でき_絵文字も1文字と数える(String ch) {
      stubCreatedPost();

      postService.create(ALICE, new CreatePostRequest(ch.repeat(280), null));

      verify(postMapper).insert(any());
    }

    @ParameterizedTest(name = "{0} を 281 文字")
    @ValueSource(strings = {"a", "あ", "😀"})
    void 本文が281文字なら400(String ch) {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> postService.create(ALICE, new CreatePostRequest(ch.repeat(281), null)));

      assertField(e, "body", "280文字以内で入力してください");
      verifyNoInteractions(postMapper);
    }

    @Test
    void 画像は4枚まで投稿できる() {
      List<String> keys = keys(4);
      when(uploadMapper.countAttachablePostImages(ALICE, keys)).thenReturn(4);
      stubCreatedPost();

      postService.create(ALICE, new CreatePostRequest("本文", keys));

      verify(postMapper).insertImages(POST_ID, keys);
    }

    @Test
    void 画像が5枚なら400で画像の確認もしない() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> postService.create(ALICE, new CreatePostRequest("本文", keys(5))));

      assertField(e, "imageKeys", "画像は4枚までです");
      verifyNoInteractions(postMapper, uploadMapper);
    }

    @Test
    void 同じ画像を2回指定したら400で画像の確認もしない() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> postService.create(ALICE, new CreatePostRequest("本文", List.of("k1", "k1"))));

      assertField(e, "imageKeys", "画像が不正です");
      verifyNoInteractions(postMapper, uploadMapper);
    }

    @Test
    void 使える画像の件数が指定した件数と違えば400で投稿しない() {
      // 他人の画像・アイコン用・使用済み・存在しないキーが混ざっている
      List<String> keys = List.of("mine", "others");
      when(uploadMapper.countAttachablePostImages(ALICE, keys)).thenReturn(1);

      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> postService.create(ALICE, new CreatePostRequest("本文", keys)));

      assertField(e, "imageKeys", "画像が不正です");
      verifyNoInteractions(postMapper);
    }

    @Test
    void 確認後に同じ画像が別の投稿で使われDBの制約違反になったら400() {
      List<String> keys = List.of("k1");
      when(uploadMapper.countAttachablePostImages(ALICE, keys)).thenReturn(1);
      doAnswer(invocation -> {
        invocation.<Post>getArgument(0).setId(POST_ID);
        return 1;
      }).when(postMapper).insert(any());
      when(postMapper.insertImages(POST_ID, keys))
          .thenThrow(new DataIntegrityViolationException("uq"));

      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> postService.create(ALICE, new CreatePostRequest("本文", keys)));

      assertField(e, "imageKeys", "画像が不正です");
      verify(postMapper, never()).findByIdWithAuthor(anyLong(), anyLong());
    }

    private PostResponse stubCreatedPost() {
      doAnswer(invocation -> {
        invocation.<Post>getArgument(0).setId(POST_ID);
        return 1;
      }).when(postMapper).insert(any());
      PostWithAuthor row = postWithAuthor(POST_ID, BASE);
      when(postMapper.findByIdWithAuthor(POST_ID, ALICE)).thenReturn(Optional.of(row));
      PostResponse response = mock(PostResponse.class);
      when(assembler.toResponse(row)).thenReturn(response);
      return response;
    }
  }

  @Nested
  class 投稿編集 {

    @Test
    void 存在しない投稿は404() {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> postService.update(ALICE, POST_ID, new UpdatePostRequest("新")))

          .isInstanceOf(NotFoundException.class);

      verify(postMapper, never()).updateBody(anyLong(), anyString());
    }

    @Test
    void 他人の投稿は403で更新しない() {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.of(post(POST_ID, BOB, "旧")));

      assertThatThrownBy(() -> postService.update(ALICE, POST_ID, new UpdatePostRequest("新")))

          .isInstanceOf(ForbiddenException.class);

      verify(postMapper, never()).updateBody(anyLong(), anyString());
    }

    @Test
    void 本文が変わっていれば更新する() {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.of(post(POST_ID, ALICE, "旧")));
      stubFoundPost();

      postService.update(ALICE, POST_ID, new UpdatePostRequest("新"));

      verify(postMapper).updateBody(POST_ID, "新");
    }

    @Test
    void 本文が同じなら更新せず編集済みにしない() {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.of(post(POST_ID, ALICE, "同じ")));
      stubFoundPost();

      postService.update(ALICE, POST_ID, new UpdatePostRequest("  同じ  "));

      verify(postMapper, never()).updateBody(anyLong(), anyString());
    }

    @ParameterizedTest(name = "画像 {0} 枚・本文空 → 成功 {1}")
    @CsvSource({"0, false", "1, true"})
    void 本文を空にできるのは画像がある投稿だけ(int images, boolean allowed) {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.of(post(POST_ID, ALICE, "旧")));
      when(postMapper.countImages(POST_ID)).thenReturn(images);
      if (allowed) {
        stubFoundPost();
        postService.update(ALICE, POST_ID, new UpdatePostRequest(""));
        verify(postMapper).updateBody(POST_ID, "");
      } else {
        BadRequestException e = catchThrowableOfType(BadRequestException.class,
            () -> postService.update(ALICE, POST_ID, new UpdatePostRequest("")));
        assertField(e, "body", "本文か画像を入力してください");
        verify(postMapper, never()).updateBody(anyLong(), anyString());
      }
    }

    @Test
    void 本文が281文字なら400() {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.of(post(POST_ID, ALICE, "旧")));

      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> postService.update(ALICE, POST_ID, new UpdatePostRequest("a".repeat(281))));

      assertField(e, "body", "280文字以内で入力してください");
    }

    private void stubFoundPost() {
      PostWithAuthor row = postWithAuthor(POST_ID, BASE);
      when(postMapper.findByIdWithAuthor(POST_ID, ALICE)).thenReturn(Optional.of(row));
      when(assembler.toResponse(row)).thenReturn(mock(PostResponse.class));
    }
  }

  @Nested
  class 投稿削除 {

    @Test
    void 存在しない投稿は404で削除しない() {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> postService.delete(ALICE, POST_ID))

          .isInstanceOf(NotFoundException.class);

      verify(postMapper, never()).delete(anyLong());
    }

    @Test
    void 他人の投稿は403で削除しない() {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.of(post(POST_ID, BOB, "本文")));

      assertThatThrownBy(() -> postService.delete(ALICE, POST_ID))

          .isInstanceOf(ForbiddenException.class);

      verify(postMapper, never()).delete(anyLong());
      verifyNoInteractions(imageStorage);
    }

    @Test
    void 画像のない投稿は削除するだけでS3には触れない() {
      when(postMapper.findById(POST_ID)).thenReturn(Optional.of(post(POST_ID, ALICE, "本文")));
      when(postMapper.findImageKeys(POST_ID)).thenReturn(List.of());

      postService.delete(ALICE, POST_ID);

      verify(postMapper).delete(POST_ID);
      verifyNoInteractions(uploadMapper, imageStorage);
    }

    @Test
    void 画像付きの投稿は画像のキーを先に読み_削除後に記録とS3の画像をコミット後に消す() {
      List<String> keys = List.of("k1", "k2");
      when(postMapper.findById(POST_ID)).thenReturn(Optional.of(post(POST_ID, ALICE, "本文")));
      when(postMapper.findImageKeys(POST_ID)).thenReturn(keys);

      postService.delete(ALICE, POST_ID);

      InOrder order = inOrder(postMapper, uploadMapper, imageStorage);
      order.verify(postMapper).findImageKeys(POST_ID);
      order.verify(postMapper).delete(POST_ID);
      order.verify(uploadMapper).deleteByKeys(keys);
      order.verify(imageStorage).deleteAfterCommit(keys);
    }
  }

  @Nested
  class 投稿詳細 {

    @Test
    void 投稿があれば応答に変換して返す() {
      PostWithAuthor row = postWithAuthor(POST_ID, BASE);
      PostResponse response = mock(PostResponse.class);
      when(postMapper.findByIdWithAuthor(POST_ID, BOB)).thenReturn(Optional.of(row));
      when(assembler.toResponse(row)).thenReturn(response);

      assertThat(postService.getPost(BOB, POST_ID)).isSameAs(response);
    }

    @Test
    void 投稿がなければ404() {
      when(postMapper.findByIdWithAuthor(POST_ID, BOB)).thenReturn(Optional.empty());

      NotFoundException e = catchThrowableOfType(NotFoundException.class,
          () -> postService.getPost(BOB, POST_ID));

      assertThat(e).hasMessage("投稿が見つかりません");
    }
  }

  @Nested
  class タイムライン {

    @ParameterizedTest(name = "{0} 件取得 → 1 ページ {1} 件・次ページあり {2}")
    @CsvSource({"0, 0, false", "1, 1, false", "20, 20, false", "21, 20, true"})
    void 一件多く取得して次ページの有無を判定する(int fetched, int pageSize, boolean hasNext) {
      List<PostWithAuthor> rows = posts(fetched);
      when(postMapper.findTimeline(ALICE, false, null, null, 21)).thenReturn(rows);
      when(assembler.toResponses(anyList())).thenAnswer(
          invocation -> Collections.nCopies(invocation.<List<?>>getArgument(0).size(),
              mock(PostResponse.class)));

      PostPageResponse page = postService.getTimeline(ALICE, TimelineTab.ALL, null);

      assertThat(page.items()).hasSize(pageSize);
      if (hasNext) {
        assertThat(PostCursor.decode(page.nextCursor())).isEqualTo(PostCursor.of(rows.get(19)));
      } else {
        assertThat(page.nextCursor()).isNull();
      }
      if (fetched == 0) {
        assertThat(page.newestCursor()).isNull();
      } else {
        assertThat(PostCursor.decode(page.newestCursor())).isEqualTo(PostCursor.of(rows.get(0)));
      }
    }

    @Test
    void フォロー中タブではフォロー中の絞り込みを指定する() {
      when(postMapper.findTimeline(ALICE, true, null, null, 21)).thenReturn(List.of());

      postService.getTimeline(ALICE, TimelineTab.FOLLOWING, null);

      verify(postMapper).findTimeline(ALICE, true, null, null, 21);
    }

    @Test
    void カーソルを指定すると続きから取得し_最新位置は返さない() {
      PostCursor cursor = new PostCursor(BASE, 50);
      List<PostWithAuthor> rows = posts(3);
      when(postMapper.findTimeline(ALICE, false, BASE, 50L, 21)).thenReturn(rows);

      PostPageResponse page = postService.getTimeline(ALICE, TimelineTab.ALL, cursor.encode());

      assertThat(page.newestCursor()).isNull();
      assertThat(page.nextCursor()).isNull();
    }

    @Test
    void カーソルが不正なら400で検索しない() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> postService.getTimeline(ALICE, TimelineTab.ALL, "invalid!"));

      assertThat(e.getCode()).isEqualTo("INVALID_PARAMETER");
      verifyNoInteractions(postMapper);
    }
  }

  @Nested
  class 新着件数 {

    @Test
    void sinceがなければ全件を対象に上限100で数える() {
      when(postMapper.countNewer(ALICE, false, null, null, 100)).thenReturn(7);

      assertThat(postService.countNew(ALICE, TimelineTab.ALL, null)).isEqualTo(7);
    }

    @Test
    void sinceの位置より新しい投稿を数える() {
      String since = new PostCursor(BASE, 50).encode();
      when(postMapper.countNewer(ALICE, true, BASE, 50L, 100)).thenReturn(100);

      assertThat(postService.countNew(ALICE, TimelineTab.FOLLOWING, since)).isEqualTo(100);
    }

    @Test
    void sinceが不正なら400() {
      assertThatThrownBy(() -> postService.countNew(ALICE, TimelineTab.ALL, "@@@"))
          .isInstanceOf(BadRequestException.class);

      verifyNoInteractions(postMapper);
    }
  }

  private static List<String> keys(int count) {
    return IntStream.rangeClosed(1, count).mapToObj(i -> "k" + i).toList();
  }

  static void assertField(BadRequestException e, String field, String message) {
    assertThat(e).isNotNull();
    assertThat(e.getCode()).isEqualTo("VALIDATION_ERROR");
    assertThat(e.getFieldErrors()).singleElement().satisfies(error -> {
      assertThat(error.field()).isEqualTo(field);
      assertThat(error.message()).isEqualTo(message);
    });
  }
}
