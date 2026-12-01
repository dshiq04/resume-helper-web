package com.jobtrack.application.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 开启定时任务：分享赞踩的月度合并（ShareReactionMergeJob）等。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
