package org.example.todobackend.module.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import org.example.todobackend.common.jackson.StrictStringDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 更新当前用户资料请求。
 *
 * <p>需要区分“字段未出现”和“字段显式为 null”：未出现的字段不改，显式 null 属于非法值。
 * 因此使用 setter 记录字段是否出现，而不是普通 record。</p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(name = "UpdateProfileRequest", description = "更新当前用户资料请求")
public class UpdateProfileRequest {

    @Schema(description = "展示昵称，1–16 个 Unicode 码点，不允许 null", example = "小章鱼")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    private String nickname;

    @Schema(description = "预置头像 ID，不允许 null", example = "octopus")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    private String avatarId;

    @JsonIgnore
    private boolean nicknamePresent;

    @JsonIgnore
    private boolean avatarIdPresent;

    public String getNickname() {
        return nickname;
    }

    @JsonSetter("nickname")
    public void setNickname(String nickname) {
        this.nickname = nickname;
        this.nicknamePresent = true;
    }

    public String getAvatarId() {
        return avatarId;
    }

    @JsonSetter("avatarId")
    public void setAvatarId(String avatarId) {
        this.avatarId = avatarId;
        this.avatarIdPresent = true;
    }

    /**
     * 请求中是否出现了 nickname 字段（即使值为 null）。
     */
    @JsonIgnore
    @Schema(hidden = true)
    public boolean isNicknamePresent() {
        return nicknamePresent;
    }

    /**
     * 请求中是否出现了 avatarId 字段（即使值为 null）。
     */
    @JsonIgnore
    @Schema(hidden = true)
    public boolean isAvatarIdPresent() {
        return avatarIdPresent;
    }
}
