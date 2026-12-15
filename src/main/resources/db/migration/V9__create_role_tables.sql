-- RBAC：角色表与用户角色关系表。
-- 本期只内置普通用户角色 USER；所有存量用户与后续注册用户都关联到该角色。
-- 角色变更在重新签发访问令牌后生效，不提供角色管理接口。

CREATE TABLE roles
(
    id         CHAR(36) CHARACTER SET ascii COLLATE ascii_bin            NOT NULL COMMENT '角色 ID（UUID v4）',
    code       VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin         NOT NULL COMMENT '角色编码，如 USER',
    name       VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '角色名称',
    created_at DATETIME(3)                                               NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    updated_at DATETIME(3)                                               NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_roles_code (code),
    CONSTRAINT ck_roles_code_length CHECK (CHAR_LENGTH(code) BETWEEN 1 AND 32),
    CONSTRAINT ck_roles_name_length CHECK (CHAR_LENGTH(name) BETWEEN 1 AND 64)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '角色表';

INSERT INTO roles (id, code, name, created_at, updated_at)
VALUES ('00000000-0000-4000-8000-000000000001', 'USER', '普通用户', CURRENT_TIMESTAMP(3), CURRENT_TIMESTAMP(3));

CREATE TABLE user_roles
(
    id         CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '关系 ID（UUID v4）',
    user_id    CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '用户 ID（users.id）',
    role_id    CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '角色 ID（roles.id）',
    created_at DATETIME(3)                                    NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    updated_at DATETIME(3)                                    NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_roles_user_role (user_id, role_id),
    KEY idx_user_roles_role_id (role_id),
    CONSTRAINT fk_user_roles_user_id FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_user_roles_role_id FOREIGN KEY (role_id) REFERENCES roles (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户角色关系表';

INSERT INTO user_roles (id, user_id, role_id, created_at, updated_at)
SELECT UUID(), u.id, '00000000-0000-4000-8000-000000000001', CURRENT_TIMESTAMP(3), CURRENT_TIMESTAMP(3)
FROM users u;
