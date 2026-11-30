package org.example.todobackend.module.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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
@Schema(name = "LoginRequest", description = "登录请求")
public class LoginRequest {

    @NotBlank(message = "请输入用户名")
    @JsonDeserialize(using = StrictTrimmedStringDeserializer.class)
    @Schema(description = "登录用户名，去除首尾空白后精确匹配，区分大小写", example = "demo")
    private String username;

    @NotEmpty(message = "请输入密码")
    @ToString.Exclude
    @JsonDeserialize(using = StrictStringDeserializer.class)
    @Schema(description = "密码，按原样精确比对", example = "123456")
    private String password;
}
