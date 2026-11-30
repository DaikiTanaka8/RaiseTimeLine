package com.raisetimeline.service;

import com.raisetimeline.dto.FollowResponse;
import com.raisetimeline.exception.BadRequestException;
import com.raisetimeline.exception.NotFoundException;
import com.raisetimeline.mapper.FollowMapper;
import com.raisetimeline.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * フォロー／解除（F13）. どちらも冪等で、二重に実行してもエラーにせず件数も二重に変わらない.
 *
 * <p>自分自身のフォローはここで 400 にし、DB の CHECK 制約（ck_follows_not_self）でも防ぐ（R06）.
 * フォロワー数は列に持たず、毎回 follows を COUNT して返す.
 */
@Service
public class FollowService {

  private final FollowMapper followMapper;
  private final UserMapper userMapper;

  public FollowService(FollowMapper followMapper, UserMapper userMapper) {
    this.followMapper = followMapper;
    this.userMapper = userMapper;
  }

  /**
   * フォローする. フォロー済みでもそのまま成功を返す.
   *
   * @throws NotFoundException ユーザーが存在しない
   * @throws BadRequestException 自分自身を指定した
   */
  @Transactional
  public FollowResponse follow(long userId, String handle) {
    long targetId = requireTarget(userId, handle);
    followMapper.insert(userId, targetId);
    return new FollowResponse(true, followMapper.countFollowers(targetId));
  }

  /**
   * フォローを解除する. 未フォローでもそのまま成功を返す.
   *
   * @throws NotFoundException ユーザーが存在しない
   * @throws BadRequestException 自分自身を指定した
   */
  @Transactional
  public FollowResponse unfollow(long userId, String handle) {
    long targetId = requireTarget(userId, handle);
    followMapper.delete(userId, targetId);
    return new FollowResponse(false, followMapper.countFollowers(targetId));
  }

  private long requireTarget(long userId, String handle) {
    long targetId = userMapper.findIdByHandle(handle).orElseThrow(NotFoundException::user);
    if (targetId == userId) {
      throw BadRequestException.selfFollow();
    }
    return targetId;
  }
}
