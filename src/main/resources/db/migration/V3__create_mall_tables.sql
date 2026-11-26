-- 积分商城：礼品目录、积分流水、兑换记录。
-- 积分余额以 point_transactions 为唯一事实来源；不新增 users.points 或 user_points 表。
-- 礼品由管理员直接维护；用户接口只读。兑换记录保存礼品快照，不建 item 外键。

CREATE TABLE mall_items
(
    id          VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin       NOT NULL COMMENT '礼品 ID：1-64 个小写字母、数字或连字符',
    name        VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '礼品名称',
    description VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '礼品说明',
    emoji       VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '礼品 emoji',
    tone        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin       NOT NULL COMMENT '礼品底色枚举',
    points      INT                                                     NOT NULL COMMENT '兑换所需积分',
    tag         VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL COMMENT '角标，可空',
    created_at  DATETIME(3)                                             NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    updated_at  DATETIME(3)                                             NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_mall_items_points_id (points, id),
    CONSTRAINT ck_mall_items_id_length CHECK (CHAR_LENGTH(id) BETWEEN 1 AND 64),
    CONSTRAINT ck_mall_items_name_length CHECK (CHAR_LENGTH(name) BETWEEN 1 AND 50),
    CONSTRAINT ck_mall_items_description_length CHECK (CHAR_LENGTH(description) BETWEEN 1 AND 200),
    CONSTRAINT ck_mall_items_emoji_length CHECK (CHAR_LENGTH(emoji) BETWEEN 1 AND 32),
    CONSTRAINT ck_mall_items_tone CHECK (tone IN ('peach', 'sky', 'lilac', 'lime', 'sand', 'stone')),
    CONSTRAINT ck_mall_items_points CHECK (points > 0),
    CONSTRAINT ck_mall_items_tag_length CHECK (tag IS NULL OR CHAR_LENGTH(tag) BETWEEN 1 AND 20)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '积分商城礼品目录';

CREATE TABLE point_transactions
(
    id           CHAR(36) CHARACTER SET ascii COLLATE ascii_bin       NOT NULL COMMENT '流水 ID（UUID v4）',
    user_id      CHAR(36) CHARACTER SET ascii COLLATE ascii_bin       NOT NULL COMMENT '归属用户 ID（users.id）',
    amount       BIGINT                                               NOT NULL COMMENT '积分变化，不能为 0',
    reason       VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin    NOT NULL COMMENT 'focus_reward/redeem/admin_adjustment',
    reference_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin    NULL COMMENT '业务关联 ID',
    note         VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL COMMENT '管理员调整备注',
    created_at   DATETIME(3)                                          NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_point_transactions_user_created (user_id, created_at, id),
    CONSTRAINT fk_point_transactions_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_point_transactions_amount CHECK (amount <> 0),
    CONSTRAINT ck_point_transactions_reason CHECK (reason IN ('focus_reward', 'redeem', 'admin_adjustment')),
    CONSTRAINT ck_point_transactions_note_length CHECK (note IS NULL OR CHAR_LENGTH(note) <= 200)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户积分流水，只追加';

CREATE TABLE redeemed_gifts
(
    id           CHAR(36) CHARACTER SET ascii COLLATE ascii_bin       NOT NULL COMMENT '兑换记录 ID（UUID v4）',
    user_id      CHAR(36) CHARACTER SET ascii COLLATE ascii_bin       NOT NULL COMMENT '归属用户 ID（users.id）',
    item_id      VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin    NOT NULL COMMENT '兑换时礼品 ID',
    item_name    VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '兑换时名称快照',
    item_emoji   VARCHAR(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '兑换时 emoji 快照',
    item_tone    VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin    NOT NULL COMMENT '兑换时底色快照',
    points_spent INT                                                 NOT NULL COMMENT '兑换实际扣除积分',
    redeemed_at  DATETIME(3)                                         NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '兑换时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_redeemed_gifts_user_redeemed (user_id, redeemed_at, id),
    CONSTRAINT fk_redeemed_gifts_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_redeemed_gifts_item_id_length CHECK (CHAR_LENGTH(item_id) BETWEEN 1 AND 64),
    CONSTRAINT ck_redeemed_gifts_name_length CHECK (CHAR_LENGTH(item_name) BETWEEN 1 AND 50),
    CONSTRAINT ck_redeemed_gifts_emoji_length CHECK (CHAR_LENGTH(item_emoji) BETWEEN 1 AND 32),
    CONSTRAINT ck_redeemed_gifts_tone CHECK (item_tone IN ('peach', 'sky', 'lilac', 'lime', 'sand', 'stone')),
    CONSTRAINT ck_redeemed_gifts_points CHECK (points_spent > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户兑换记录，保存礼品快照';
