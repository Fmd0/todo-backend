package org.example.todobackend.module.focus.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.example.todobackend.module.focus.entity.UserFocusDaily;

import java.time.LocalDate;

/**
 * 每日专注汇总 Mapper。
 */
public interface UserFocusDailyMapper {

    @Select("""
            SELECT user_id, focus_date, focus_seconds, qualified, qualified_at, updated_at
            FROM user_focus_daily
            WHERE user_id = #{userId} AND focus_date = #{focusDate}
            """)
    UserFocusDaily selectByUserAndDate(@Param("userId") String userId,
                                       @Param("focusDate") LocalDate focusDate);

    @Select("""
            SELECT user_id, focus_date, focus_seconds, qualified, qualified_at, updated_at
            FROM user_focus_daily
            WHERE user_id = #{userId} AND focus_date = #{focusDate}
            FOR UPDATE
            """)
    UserFocusDaily selectForUpdate(@Param("userId") String userId,
                                   @Param("focusDate") LocalDate focusDate);

    @Insert("""
            INSERT INTO user_focus_daily
                (user_id, focus_date, focus_seconds, qualified, qualified_at, updated_at)
            VALUES
                (#{userId}, #{focusDate}, #{focusSeconds}, #{qualified}, #{qualifiedAt}, #{updatedAt})
            """)
    int insert(UserFocusDaily daily);

    @Update("""
            UPDATE user_focus_daily
            SET focus_seconds = #{focusSeconds},
                qualified = #{qualified},
                qualified_at = #{qualifiedAt},
                updated_at = #{updatedAt}
            WHERE user_id = #{userId} AND focus_date = #{focusDate}
            """)
    int update(UserFocusDaily daily);
}
