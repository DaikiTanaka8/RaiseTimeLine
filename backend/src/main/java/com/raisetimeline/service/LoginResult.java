package com.raisetimeline.service;

import com.raisetimeline.entity.User;

/**
 * 登録・ログインの結果.
 *
 * @param user ログインしたユーザー
 * @param refreshToken Cookie に入れる生のリフレッシュトークン
 */
public record LoginResult(User user, String refreshToken) {
}
