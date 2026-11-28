package org.example.todobackend.module.focus.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.example.todobackend.module.focus.entity.UserFocusStreak;

/**
 * 连续专注天数 Mapper。
 */
public interface UserFocusStreakMapper {

    @Select("""
            SELECT user_id, current_streak_days, last_qualified_date, updated_at
            FROM user_focus_streaks
            WHERE user_id = #{userId}
            """)
    UserFocusStreak selectByUserId(@Param("userId") String userId);

    @Select("""
            SELECT user_id, current_streak_days, last_qualified_date, updated_at
            FROM user_focus_streaks
            WHERE user_id = #{userId}
            FOR UPDATE
            """)
    UserFocusStreak selectForUpdate(@Param("userId") String userId);

    @Insert("""
            INSERT INTO user_focus_streaks
                (user_id, current_streak_days, last_qualified_date, updated_at)
            VALUES
                (#{userId}, #{currentStreakDays}, #{lastQualifiedDate}, #{updatedAt})
            """)
    int insert(UserFocusStreak streak);

    @Update("""
            UPDATE user_focus_streaks
            SET current_streak_days = #{currentStreakDays},
                last_qualified_date = #{lastQualifiedDate},
                updated_at = #{updatedAt}
            WHERE user_id = #{userId}
            """)
    int update(UserFocusStreak streak);
}
