package com.raisetimeline.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.raisetimeline.dto.FollowResponse;
import com.raisetimeline.dto.LikeResponse;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.mapper.FollowMapper;
import com.raisetimeline.mapper.LikeMapper;
import com.raisetimeline.mapper.PostMapper;
import com.raisetimeline.mapper.UserMapper;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * LikeService（F11）・FollowService（F13）の単体テスト.
 *
 * <p>どちらも冪等: 登録・削除が 0 件（済み・未）でもエラーにせず、操作後の件数を数え直して返す.
 */
@ExtendWith(MockitoExtension.class)
class LikeAndFollowServiceTest {

  private static final long ALICE = 1;
  private static final long BOB = 2;
  private static final long POST_ID = 10;

  @Mock
  private LikeMapper likeMapper;
  @Mock
  private FollowMapper followMapper;
  @Mock
  private PostMapper postMapper;
  @Mock
  private UserMapper userMapper;

  private LikeService likeService;
  private FollowService followService;

  @BeforeEach
  void setUp() {
    likeService = new LikeService(likeMapper, postMapper);
    followService = new FollowService(followMapper, userMapper);
  }

  @Nested
  class いいね {

    @Test
    void いいねすると登録してから件数を数え直し_いいね済みを返す() {
      when(postMapper.existsById(POST_ID)).thenReturn(true);
      when(likeMapper.countByPostId(POST_ID)).thenReturn(3L);

      LikeResponse response = likeService.like(ALICE, POST_ID);

      assertThat(response).isEqualTo(new LikeResponse(3, true));
      InOrder order = inOrder(likeMapper);
      order.verify(likeMapper).insert(ALICE, POST_ID);
      order.verify(likeMapper).countByPostId(POST_ID);
    }

    @Test
    void 解除すると削除してから件数を数え直し_未いいねを返す() {
      when(postMapper.existsById(POST_ID)).thenReturn(true);
      when(likeMapper.countByPostId(POST_ID)).thenReturn(0L);

      assertThat(likeService.unlike(ALICE, POST_ID)).isEqualTo(new LikeResponse(0, false));
      verify(likeMapper).delete(ALICE, POST_ID);
    }

    @Test
    void 投稿がなければいいねも解除も404で何もしない() {
      when(postMapper.existsById(POST_ID)).thenReturn(false);

      assertThatThrownBy(() -> likeService.like(ALICE, POST_ID))
          .isInstanceOf(NotFoundException.class);
      assertThatThrownBy(() -> likeService.unlike(ALICE, POST_ID))
          .isInstanceOf(NotFoundException.class);
      verify(likeMapper, never()).insert(anyLong(), anyLong());
      verify(likeMapper, never()).delete(anyLong(), anyLong());
    }
  }

  @Nested
  class フォロー {

    @Test
    void フォローすると登録してからフォロワー数を数え直す() {
      when(userMapper.findIdByHandle("Bob")).thenReturn(Optional.of(BOB));
      when(followMapper.countFollowers(BOB)).thenReturn(5L);

      FollowResponse response = followService.follow(ALICE, "Bob");

      assertThat(response).isEqualTo(new FollowResponse(true, 5));
      verify(followMapper).insert(ALICE, BOB);
    }

    @Test
    void 解除すると削除してからフォロワー数を数え直す() {
      when(userMapper.findIdByHandle("bob")).thenReturn(Optional.of(BOB));
      when(followMapper.countFollowers(BOB)).thenReturn(4L);

      assertThat(followService.unfollow(ALICE, "bob")).isEqualTo(new FollowResponse(false, 4));
      verify(followMapper).delete(ALICE, BOB);
    }

    @Test
    void 存在しないユーザーは404() {
      when(userMapper.findIdByHandle("nobody")).thenReturn(Optional.empty());

      assertThatThrownBy(() -> followService.follow(ALICE, "nobody"))
          .isInstanceOf(NotFoundException.class).hasMessage("ユーザーが見つかりません");
      verify(followMapper, never()).insert(anyLong(), anyLong());
    }

    @Test
    void 自分自身はフォローも解除も400() {
      when(userMapper.findIdByHandle("alice")).thenReturn(Optional.of(ALICE));

      BadRequestException follow = catchThrowableOfType(BadRequestException.class,
          () -> followService.follow(ALICE, "alice"));
      BadRequestException unfollow = catchThrowableOfType(BadRequestException.class,
          () -> followService.unfollow(ALICE, "alice"));

      assertThat(follow.getCode()).isEqualTo("SELF_FOLLOW");
      assertThat(unfollow.getCode()).isEqualTo("SELF_FOLLOW");
      verify(followMapper, never()).insert(anyLong(), anyLong());
      verify(followMapper, never()).delete(anyLong(), anyLong());
    }
  }
}
