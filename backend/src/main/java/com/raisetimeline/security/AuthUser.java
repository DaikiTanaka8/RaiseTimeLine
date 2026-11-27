package com.raisetimeline.security;

/**
 * ログイン中のユーザー（SecurityContext の principal）. user_id は必ずここから取る.
 *
 * @param id users.id
 */
public record AuthUser(long id) {
}
