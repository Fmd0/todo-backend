package org.example.todobackend.module.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.example.todobackend.common.jackson.StrictStringDeserializer;
import org.example.todobackend.common.jackson.StrictTrimmedStringDeserializer;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(name = "RegisterRequest", description = "注册请求")
public class RegisterRequest {

    @NotBlank(message = "请输入用户名")
    @Size(min = 2, message = "用户名至少需要 2 个字符")
    @Size(max = 32, message = "用户名最多 32 个字符")
    @Pattern(regexp = "^[^\\s\\p{Cntrl}]*$", message = "用户名不能包含空白或控制字符")
    @JsonDeserialize(using = StrictTrimmedStringDeserializer.class)
    @Schema(description = "登录用户名，2–32 个字符，不含空白或控制字符", example = "demo")
    private String username;

    @NotEmpty(message = "请输入密码")
    @Size(min = 6, message = "密码至少需要 6 位")
    @Size(max = 64, message = "密码最多 64 位")
    @Pattern(regexp = "^(?!\\s*$)[^\\p{Cntrl}]*$", message = "密码不能为空白字符或包含控制字符")
    @ToString.Exclude
    @JsonDeserialize(using = StrictStringDeserializer.class)
    @Schema(description = "密码，6–64 位", example = "123456")
    private String password;
}
