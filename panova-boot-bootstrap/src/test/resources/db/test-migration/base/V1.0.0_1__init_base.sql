CREATE TABLE sys_dict
(
    id        BIGINT      NOT NULL PRIMARY KEY,
    code      VARCHAR(64) NOT NULL,
    name      VARCHAR(64) NOT NULL,
    tenant_id BIGINT,
    deleted   SMALLINT    NOT NULL DEFAULT 0
);

CREATE TABLE sys_dict_item
(
    id        BIGINT      NOT NULL PRIMARY KEY,
    dict_id   BIGINT      NOT NULL,
    dict_code VARCHAR(64) NOT NULL,
    label     VARCHAR(64) NOT NULL,
    val       VARCHAR(64) NOT NULL,
    deleted   SMALLINT    NOT NULL DEFAULT 0
);

CREATE TABLE sys_code_rule
(
    id        BIGINT      NOT NULL PRIMARY KEY,
    rule_code VARCHAR(64) NOT NULL,
    deleted   SMALLINT    NOT NULL DEFAULT 0
);

CREATE TABLE sys_message_template
(
    id      BIGINT      NOT NULL PRIMARY KEY,
    code    VARCHAR(64) NOT NULL,
    deleted SMALLINT    NOT NULL DEFAULT 0
);
