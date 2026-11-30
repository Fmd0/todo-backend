package org.example.todobackend.module.focus.service;

import org.example.todobackend.module.focus.dto.FocusStreakResponse;
import org.example.todobackend.module.focus.dto.WeeklyFocusStatsResponse;

public interface FocusStatsService {

    WeeklyFocusStatsResponse getWeekly(String userId);

    FocusStreakResponse getStreak(String userId);
}
