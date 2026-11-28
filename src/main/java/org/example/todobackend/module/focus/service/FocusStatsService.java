package org.example.todobackend.module.focus.service;

import org.example.todobackend.module.focus.dto.FocusStreakResponse;
import org.example.todobackend.module.focus.dto.WeeklyFocusStatsResponse;

/**
 * 个人专注统计只读接口。
 */
public interface FocusStatsService {

    WeeklyFocusStatsResponse getWeekly(String userId);

    FocusStreakResponse getStreak(String userId);
}
