package org.example.todobackend.module.task.validation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TaskFieldRulesTest {

    private Map<String, String> errors;

    @BeforeEach
    void setUp() {
        errors = new LinkedHashMap<>();
    }

    @Test
    void titleTrimsAndCountsCodePoints() {
        assertThat(TaskFieldRules.title(" 写周报 ", errors)).isEqualTo("写周报");
        assertThat(errors).isEmpty();

        String emojiTitle = "🐙".repeat(200);
        assertThat(TaskFieldRules.title(emojiTitle, errors)).isEqualTo(emojiTitle);
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void titleRejectsBlank(String raw) {
        assertThat(TaskFieldRules.title(raw, errors)).isNull();
        assertThat(errors).containsEntry("title", TaskFieldRules.TITLE_REQUIRED);
    }

    @Test
    void titleRejectsMoreThan200CodePoints() {
        assertThat(TaskFieldRules.title("a".repeat(201), errors)).isNull();
        assertThat(errors).containsEntry("title", TaskFieldRules.TITLE_TOO_LONG);
    }

    @Test
    void durationAcceptsBoundaryValues() {
        assertThat(TaskFieldRules.durationMinutes(1, errors)).isEqualTo(1);
        assertThat(TaskFieldRules.durationMinutes(5999, errors)).isEqualTo(5999);
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 6000})
    void durationRejectsOutOfRange(int raw) {
        assertThat(TaskFieldRules.durationMinutes(raw, errors)).isNull();
        assertThat(errors).containsEntry("durationMinutes", TaskFieldRules.DURATION_RANGE);
    }

    @Test
    void durationRejectsMissing() {
        assertThat(TaskFieldRules.durationMinutes(null, errors)).isNull();
        assertThat(errors).containsEntry("durationMinutes", TaskFieldRules.DURATION_REQUIRED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"anytime", "morning", "afternoon", "evening"})
    void timeTypeAcceptsEnums(String raw) {
        assertThat(TaskFieldRules.timeType(raw, errors)).isEqualTo(raw);
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void timeTypeRejectsMissing(String raw) {
        assertThat(TaskFieldRules.timeType(raw, errors)).isNull();
        assertThat(errors).containsEntry("timeType", TaskFieldRules.TIME_TYPE_REQUIRED);
    }

    @Test
    void timeTypeRejectsUnknownValue() {
        assertThat(TaskFieldRules.timeType("night", errors)).isNull();
        assertThat(errors).containsEntry("timeType", TaskFieldRules.TIME_TYPE_INVALID);
    }

    @Test
    void dateParsesLiteralCalendarDate() {
        assertThat(TaskFieldRules.date("2026-11-25", errors)).isEqualTo(LocalDate.of(2026, 11, 25));
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void dateRejectsMissing(String raw) {
        assertThat(TaskFieldRules.date(raw, errors)).isNull();
        assertThat(errors).containsEntry("date", TaskFieldRules.DATE_REQUIRED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-1-1", "2026-02-30", "2026-13-01", "20261125", "2026/11/25", "abc"})
    void dateRejectsInvalidValues(String raw) {
        assertThat(TaskFieldRules.date(raw, errors)).isNull();
        assertThat(errors).containsEntry("date", TaskFieldRules.DATE_INVALID);
    }

    @Test
    void emojiAcceptsEmptyAsNullAndCountsCodePoints() {
        assertThat(TaskFieldRules.emoji(null, errors)).isNull();
        assertThat(TaskFieldRules.emoji("", errors)).isNull();
        assertThat(errors).isEmpty();

        String emoji = "🐙".repeat(32);
        assertThat(TaskFieldRules.emoji(emoji, errors)).isEqualTo(emoji);
        assertThat(errors).isEmpty();
    }

    @Test
    void emojiRejectsMoreThan32CodePoints() {
        assertThat(TaskFieldRules.emoji("a".repeat(33), errors)).isNull();
        assertThat(errors).containsEntry("emoji", TaskFieldRules.EMOJI_TOO_LONG);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void iconToneFallsBackToNeutral(String raw) {
        assertThat(TaskFieldRules.iconTone(raw, errors)).isEqualTo("neutral");
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"morning", "afternoon", "evening", "anytime", "neutral"})
    void iconToneAcceptsEnums(String raw) {
        assertThat(TaskFieldRules.iconTone(raw, errors)).isEqualTo(raw);
        assertThat(errors).isEmpty();
    }

    @Test
    void iconToneRejectsUnknownValue() {
        assertThat(TaskFieldRules.iconTone("dark", errors)).isNull();
        assertThat(errors).containsEntry("iconTone", TaskFieldRules.ICON_TONE_INVALID);
    }

    @Test
    void notesTrimsAndTreatsEmptyAsNull() {
        assertThat(TaskFieldRules.notes(null, errors)).isNull();
        assertThat(TaskFieldRules.notes("   ", errors)).isNull();
        assertThat(TaskFieldRules.notes(" 先整理数据 ", errors)).isEqualTo("先整理数据");
        assertThat(errors).isEmpty();

        assertThat(TaskFieldRules.notes("a".repeat(2000), errors)).hasSize(2000);
        assertThat(errors).isEmpty();
    }

    @Test
    void notesRejectsMoreThan2000CodePoints() {
        assertThat(TaskFieldRules.notes("a".repeat(2001), errors)).isNull();
        assertThat(errors).containsEntry("notes", TaskFieldRules.NOTES_TOO_LONG);
    }
}
