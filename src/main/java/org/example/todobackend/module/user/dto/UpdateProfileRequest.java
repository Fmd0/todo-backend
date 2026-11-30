package org.example.todobackend.module.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import org.example.todobackend.common.jackson.StrictStringDeserializer;
import org.example.todobackend.common.jackson.StrictTrimmedStringDeserializer;

@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(name = "UpdateProfileRequest", description = "更新当前用户资料请求")
public class UpdateProfileRequest {

    @Getter
    @Size(max = 16, message = "昵称最多 16 个字符")
    @Pattern(regexp = "^.*\\S.*$", message = "昵称不能为空")
    @Pattern(regexp = "^[^\\p{Cntrl}]*$", message = "昵称不能包含控制字符")
    @Schema(description = "展示昵称，1–16 个字符，不允许 null", example = "小章鱼")
    @JsonDeserialize(using = StrictTrimmedStringDeserializer.class)
    private String nickname;

    @Getter
    @Pattern(regexp = "^(octopus|fox|whale|cat|rabbit|sunflower|penguin|moon)?$", message = "头像不存在")
    @Schema(description = "预置头像 ID，不允许 null", example = "octopus")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    private String avatarId;

    @JsonIgnore
    private boolean nicknamePresent;

    @JsonIgnore
    private boolean avatarIdPresent;

    @JsonSetter("nickname")
    public void setNickname(String nickname) {
        this.nickname = nickname;
        this.nicknamePresent = true;
    }

    @JsonSetter("avatarId")
    public void setAvatarId(String avatarId) {
        this.avatarId = avatarId;
        this.avatarIdPresent = true;
    }

    @JsonIgnore
    @Schema(hidden = true)
    public boolean isNicknamePresent() {
        return nicknamePresent;
    }

    @JsonIgnore
    @Schema(hidden = true)
    public boolean isAvatarIdPresent() {
        return avatarIdPresent;
    }
}
