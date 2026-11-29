package com.raisetimeline.service;

import com.raisetimeline.dto.LikeResponse;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.mapper.LikeMapper;
import com.raisetimeline.mapper.PostMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * いいね／解除（F11）. どちらも冪等で、二重に実行してもエラーにせず件数も二重に変わらない.
 *
 * <p>件数は列に持たず、毎回 likes を COUNT して返す（第三者のいいねも常に反映される）.
 */
@Service
public class LikeService {

  private final LikeMapper likeMapper;
  private final PostMapper postMapper;

  public LikeService(LikeMapper likeMapper, PostMapper postMapper) {
    this.likeMapper = likeMapper;
    this.postMapper = postMapper;
  }

  /**
   * いいねする. いいね済みでもそのまま成功を返す.
   *
   * @throws NotFoundException 投稿が存在しない
   */
  @Transactional
  public LikeResponse like(long userId, long postId) {
    requirePost(postId);
    likeMapper.insert(userId, postId);
    return new LikeResponse(likeMapper.countByPostId(postId), true);
  }

  /**
   * いいねを外す. 未いいねでもそのまま成功を返す.
   *
   * @throws NotFoundException 投稿が存在しない
   */
  @Transactional
  public LikeResponse unlike(long userId, long postId) {
    requirePost(postId);
    likeMapper.delete(userId, postId);
    return new LikeResponse(likeMapper.countByPostId(postId), false);
  }

  private void requirePost(long postId) {
    if (!postMapper.existsById(postId)) {
      throw NotFoundException.post();
    }
  }
}
