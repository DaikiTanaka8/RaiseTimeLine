package com.raisetimeline.service;

import static com.raisetimeline.service.Fixtures.BASE;
import static com.raisetimeline.service.Fixtures.comment;
import static com.raisetimeline.service.Fixtures.commentWithAuthor;
import static com.raisetimeline.service.Fixtures.comments;
import static com.raisetimeline.service.PostServiceTest.assertField;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.raisetimeline.dto.CommentPageResponse;
import com.raisetimeline.dto.CommentRequest;
import com.raisetimeline.dto.CommentResponse;
import com.raisetimeline.entity.Comment;
import com.raisetimeline.entity.CommentWithAuthor;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.ForbiddenException;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.mapper.CommentMapper;
import com.raisetimeline.mapper.PostMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * CommentService の単体テスト（F08〜F10）. 本文は 1〜140 文字（R03）、編集・削除はコメントした本人のみ（R07）.
 */
@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

  private static final long ALICE = 1;
  private static final long BOB = 2;
  private static final long POST_ID = 10;
  private static final long COMMENT_ID = 100;

  @Mock
  private CommentMapper commentMapper;
  @Mock
  private PostMapper postMapper;
  @Mock
  private ImageStorage imageStorage;
  @InjectMocks
  private CommentService commentService;

  @Nested
  class 一覧 {

    @ParameterizedTest(name = "{0} 件取得 → {1} 件・次ページあり {2}")
    @CsvSource({"0, 0, false", "20, 20, false", "21, 20, true"})
    void 一件多く取得して次ページの有無を判定する(int fetched, int pageSize, boolean hasNext) {
      List<CommentWithAuthor> rows = comments(fetched);
      when(postMapper.existsById(POST_ID)).thenReturn(true);
      when(commentMapper.findByPostId(POST_ID, null, null, 21)).thenReturn(rows);

      CommentPageResponse page = commentService.list(POST_ID, null);

      assertThat(page.items()).hasSize(pageSize);
      if (hasNext) {
        CommentWithAuthor last = rows.get(19);
        assertThat(PostCursor.decode(page.nextCursor()))
            .isEqualTo(new PostCursor(last.getCreatedAt(), last.getId()));
      } else {
        assertThat(page.nextCursor()).isNull();
      }
    }

    @Test
    void カーソルの続きから取得する() {
      when(postMapper.existsById(POST_ID)).thenReturn(true);
      when(commentMapper.findByPostId(POST_ID, BASE, 5L, 21)).thenReturn(List.of());

      commentService.list(POST_ID, new PostCursor(BASE, 5).encode());

      verify(commentMapper).findByPostId(POST_ID, BASE, 5L, 21);
    }

    @Test
    void 投稿がなければ404() {
      when(postMapper.existsById(POST_ID)).thenReturn(false);

      assertThatThrownBy(() -> commentService.list(POST_ID, null))
          .isInstanceOf(NotFoundException.class).hasMessage("投稿が見つかりません");
      verifyNoInteractions(commentMapper);
    }

    @Test
    void カーソルが不正なら投稿を確認する前に400() {
      assertThatThrownBy(() -> commentService.list(POST_ID, "!!"))
          .isInstanceOf(BadRequestException.class);
      verifyNoInteractions(postMapper, commentMapper);
    }
  }

  @Nested
  class コメント投稿 {

    @ParameterizedTest(name = "{0} 文字")
    @ValueSource(ints = {1, 140})
    void 本文が1文字から140文字ならログイン中のユーザーとしてコメントする(int length) {
      when(postMapper.existsById(POST_ID)).thenReturn(true);
      doAnswer(invocation -> {
        invocation.<Comment>getArgument(0).setId(COMMENT_ID);
        return 1;
      }).when(commentMapper).insert(any());
      CommentWithAuthor row = commentWithAuthor(COMMENT_ID, BASE);
      row.setAuthorAvatarKey("avatars/b.png");
      when(commentMapper.findByIdWithAuthor(COMMENT_ID)).thenReturn(Optional.of(row));
      when(imageStorage.presignedUrl("avatars/b.png")).thenReturn("https://signed/b.png");

      CommentResponse response = commentService.create(
          BOB, POST_ID, new CommentRequest("😀".repeat(length)));

      ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
      verify(commentMapper).insert(captor.capture());
      assertThat(captor.getValue().getUserId()).isEqualTo(BOB);
      assertThat(captor.getValue().getPostId()).isEqualTo(POST_ID);
      assertThat(response.id()).isEqualTo(COMMENT_ID);
      assertThat(response.author().avatarUrl()).isEqualTo("https://signed/b.png");
      assertThat(response.edited()).isFalse();
    }

    @Test
    void 空白だけの本文は400() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> commentService.create(BOB, POST_ID, new CommentRequest(" \n ")));

      assertField(e, "body", "コメントを入力してください");
      verifyNoInteractions(postMapper, commentMapper);
    }

    @Test
    void 本文が141文字なら400() {
      BadRequestException e = catchThrowableOfType(BadRequestException.class,
          () -> commentService.create(BOB, POST_ID, new CommentRequest("あ".repeat(141))));

      assertField(e, "body", "140文字以内で入力してください");
      verifyNoInteractions(postMapper, commentMapper);
    }

    @Test
    void 投稿がなければ404で登録しない() {
      when(postMapper.existsById(POST_ID)).thenReturn(false);

      assertThatThrownBy(() -> commentService.create(BOB, POST_ID, new CommentRequest("本文")))
          .isInstanceOf(NotFoundException.class);
      verifyNoInteractions(commentMapper);
    }
  }

  @Nested
  class 編集 {

    @Test
    void 存在しないコメントは404() {
      when(commentMapper.findById(COMMENT_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> commentService.update(BOB, COMMENT_ID, new CommentRequest("新")))
          .isInstanceOf(NotFoundException.class).hasMessage("コメントは削除されています");
    }

    @Test
    void 投稿者本人でも他人のコメントは403() {
      // ALICE は投稿者だが、コメントしたのは BOB
      when(commentMapper.findById(COMMENT_ID))
          .thenReturn(Optional.of(comment(COMMENT_ID, POST_ID, BOB, "旧")));

      assertThatThrownBy(() -> commentService.update(ALICE, COMMENT_ID, new CommentRequest("新")))
          .isInstanceOf(ForbiddenException.class);
      verify(commentMapper, never()).updateBody(anyLong(), anyString());
    }

    @Test
    void 本文が変わっていれば更新し_同じなら更新しない() {
      when(commentMapper.findById(COMMENT_ID))
          .thenReturn(Optional.of(comment(COMMENT_ID, POST_ID, BOB, "旧")));
      when(commentMapper.findByIdWithAuthor(COMMENT_ID))
          .thenReturn(Optional.of(commentWithAuthor(COMMENT_ID, BASE)));

      commentService.update(BOB, COMMENT_ID, new CommentRequest("旧"));
      verify(commentMapper, never()).updateBody(anyLong(), anyString());

      commentService.update(BOB, COMMENT_ID, new CommentRequest("新"));
      verify(commentMapper).updateBody(COMMENT_ID, "新");
    }

    @Test
    void 本文が不正なら400で更新しない() {
      when(commentMapper.findById(COMMENT_ID))
          .thenReturn(Optional.of(comment(COMMENT_ID, POST_ID, BOB, "旧")));

      assertThatThrownBy(() -> commentService.update(BOB, COMMENT_ID, new CommentRequest("")))
          .isInstanceOf(BadRequestException.class);
      verify(commentMapper, never()).updateBody(anyLong(), anyString());
    }
  }

  @Nested
  class 削除 {

    @Test
    void 本人なら削除する() {
      when(commentMapper.findById(COMMENT_ID))
          .thenReturn(Optional.of(comment(COMMENT_ID, POST_ID, BOB, "本文")));

      commentService.delete(BOB, COMMENT_ID);

      verify(commentMapper).delete(COMMENT_ID);
    }

    @Test
    void 他人のコメントは403で削除しない() {
      when(commentMapper.findById(COMMENT_ID))
          .thenReturn(Optional.of(comment(COMMENT_ID, POST_ID, BOB, "本文")));

      assertThatThrownBy(() -> commentService.delete(ALICE, COMMENT_ID))
          .isInstanceOf(ForbiddenException.class);
      verify(commentMapper, never()).delete(anyLong());
    }

    @Test
    void 存在しないコメントは404() {
      when(commentMapper.findById(COMMENT_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> commentService.delete(BOB, COMMENT_ID))
          .isInstanceOf(NotFoundException.class);
      verify(commentMapper, never()).delete(anyLong());
    }
  }
}
