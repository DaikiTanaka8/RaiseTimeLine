package com.raisetimeline.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定期処理（@Scheduled）を有効にする. 期限切れのリフレッシュトークンの削除に使う.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
