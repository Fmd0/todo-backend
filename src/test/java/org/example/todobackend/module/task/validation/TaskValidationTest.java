package org.example.todobackend.module.task.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.example.todobackend.module.task.dto.TaskSaveRequest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TaskValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void acceptsValidTask() {
        assertThat(validator.validate(validTask())).isEmpty();
        assertThat(validator.validate(new TaskSaveRequest("a".repeat(200), 1, "anytime", "2026-11-25", "a".repeat(
            32), "neutral", "a".repeat(2000)))).isEmpty();
    }

    @Test
    void validatesTitle() {
        assertThat(message(new TaskSaveRequest(null, 30, "afternoon", "2026-11-25", null, null, null), "title"))
            .isEqualTo("任务标题不能为空");
        assertThat(message(new TaskSaveRequest("   ", 30, "afternoon", "2026-11-25", null, null, null), "title"))
            .isEqualTo("任务标题不能为空");
        assertThat(message(new TaskSaveRequest("a".repeat(201), 30, "afternoon", "2026-11-25", null, null, null),
                           "title")).isEqualTo("任务标题最多 200 个字符");
    }

    @Test
    void validatesDuration() {
        assertThat(message(new TaskSaveRequest("任务", null, "afternoon", "2026-11-25", null, null, null),
                           "durationMinutes")).isEqualTo("请输入专注时长");
        assertThat(message(new TaskSaveRequest("任务", 0, "afternoon", "2026-11-25", null, null, null),
                           "durationMinutes")).isEqualTo("专注时长必须在 1 到 5999 分钟之间");
        assertThat(message(new TaskSaveRequest("任务", 6000, "afternoon", "2026-11-25", null, null, null),
                           "durationMinutes")).isEqualTo("专注时长必须在 1 到 5999 分钟之间");
        assertThat(validator.validate(new TaskSaveRequest("任务", 5999, "afternoon", "2026-11-25", null, null,
                                                          null))).isEmpty();
    }

    @Test
    void validatesTimeType() {
        assertThat(message(new TaskSaveRequest("任务", 30, null, "2026-11-25", null, null, null), "timeType"))
            .isEqualTo("请选择任务时间段");
        assertThat(message(new TaskSaveRequest("任务", 30, "night", "2026-11-25", null, null, null), "timeType"))
            .isEqualTo("任务时间段不合法");
    }

    @Test
    void validatesDateFormat() {
        assertThat(message(new TaskSaveRequest("任务", 30, "afternoon", null, null, null, null), "date"))
            .isEqualTo("请选择任务日期");
        for (String date : new String[]{"2026-1-1", "20261125", "2026/11/25", "abc"}) {
            assertThat(message(new TaskSaveRequest("任务", 30, "afternoon", date, null, null, null), "date"))
                .isEqualTo("任务日期格式不正确");
        }
    }

    @Test
    void calendarDayValidityIsHandledByParseFailure() {
        assertThat(validator.validate(new TaskSaveRequest("任务", 30, "afternoon", "2026-02-30", null, null,
                                                          null))).isEmpty();
    }

    @Test
    void validatesOptionalFields() {
        assertThat(validator.validate(new TaskSaveRequest("任务", 30, "afternoon", "2026-11-25", "", "", "")))
            .isEmpty();
        assertThat(message(new TaskSaveRequest("任务", 30, "afternoon", "2026-11-25", "a".repeat(33), null, null),
                           "emoji")).isEqualTo("任务图标最多 32 个字符");
        assertThat(message(new TaskSaveRequest("任务", 30, "afternoon", "2026-11-25", null, "dark", null),
                           "iconTone")).isEqualTo("任务图标背景不合法");
        assertThat(message(new TaskSaveRequest("任务", 30, "afternoon", "2026-11-25", null, null, "a".repeat(2001)),
                           "notes")).isEqualTo("备注最多 2000 个字符");
    }

    @Test
    void reportsAllInvalidFields() {
        TaskSaveRequest request = new TaskSaveRequest("任务", 6000, "night", "2026/11/25", "a".repeat(33), "dark",
                                                      "a".repeat(2001));

        assertThat(validator.validate(request)).hasSize(6);
    }

    private TaskSaveRequest validTask() {
        return new TaskSaveRequest("写周报", 30, "afternoon", "2026-11-25", "📝", "afternoon", "先整理数据");
    }

    private String message(Object bean, String field) {
        return validator.validate(bean)
            .stream()
            .filter(violation -> violation.getPropertyPath().toString().equals(field))
            .map(ConstraintViolation::getMessage)
            .findFirst()
            .orElse(null);
    }
}
