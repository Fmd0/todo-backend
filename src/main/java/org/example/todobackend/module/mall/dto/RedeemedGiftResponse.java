package org.example.todobackend.module.mall.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "RedeemedGift", description = "已兑换礼品")
public class RedeemedGiftResponse {

    @Schema(description = "兑换记录 ID", example = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d")
    private String id;

    @Schema(description = "兑换时礼品 ID", example = "makeup-card")
    private String itemId;

    @Schema(description = "兑换时名称快照", example = "补签卡")
    private String name;

    @Schema(description = "兑换时 emoji 快照", example = "🎟️")
    private String emoji;

    @Schema(description = "兑换时底色快照", example = "peach")
    private String tone;

    @Schema(description = "实际扣除积分", example = "2000")
    private int points;

    @Schema(description = "兑换时间（UTC）", example = "2026-11-26T05:00:00.000Z")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant redeemedAt;
}
