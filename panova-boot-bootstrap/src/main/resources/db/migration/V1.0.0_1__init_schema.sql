-- ============================================================
-- Panova Boot V1.0.0_1 - 表结构初始化
-- 系统、租户、日志、文件服务、后台任务、编码规则、消息中心与回收站的基础表结构；初始数据见 V1.0.0_2，可选业务模块由各模块迁移负责
-- 字段约定 : id 首列，业务字段居中；有 created_at 的表将 tenant_id（如有）紧邻其前，公共审计字段按 BaseDO 顺序收尾
--            无 created_at 的表按对应 DO 的字段顺序排列
-- 租户约定 : 共享 schema；tenant_id IS NULL 为平台行，非空为租户行，唯一索引分别约束平台和各租户
-- 索引约定 : 非唯一索引一律带 deleted = 0；status、deleted 列一律加 CHECK；索引与约束命名为 uk_ / idx_ / ck_ 加完整表名和列名
-- ============================================================

-- ============================================================
-- 一、全局用户与身份
-- ============================================================

-- ------------------------------------------------------------
-- sys_user
-- ------------------------------------------------------------
CREATE TABLE sys_user
(
    id                        BIGINT       NOT NULL,
    account                   VARCHAR(64)  NOT NULL,
    nickname                  VARCHAR(64),
    real_name                 VARCHAR(64),
    email                     VARCHAR(128),
    phone                     VARCHAR(32),
    avatar                    VARCHAR(512),
    gender                    SMALLINT     NOT NULL DEFAULT 0,
    status                    SMALLINT     NOT NULL DEFAULT 1,
    last_login_ip             VARCHAR(64),
    last_login_time           TIMESTAMPTZ(6),
    last_password_update_time TIMESTAMPTZ(6),
    password_change_required  SMALLINT     NOT NULL DEFAULT 0,
    preferences               TEXT,
    signature_file_id         BIGINT,
    created_at                TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by                BIGINT,
    created_by_name           VARCHAR(64),
    updated_at                TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by                BIGINT,
    updated_by_name           VARCHAR(64),
    version                   INTEGER      NOT NULL DEFAULT 0,
    deleted                   SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_user_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_user_deleted CHECK (deleted IN (0, 1))
);
-- 账号唯一性由未删除记录的部分唯一索引约束：逻辑删除账号后释放 account，可重新注册同名账号，与 sys_identity / sys_tenant 约定一致
CREATE UNIQUE INDEX uk_sys_user_account ON sys_user (LOWER(account)) WHERE deleted = 0;
CREATE INDEX        idx_sys_user_created_at ON sys_user (created_at DESC, id DESC);
COMMENT ON TABLE  sys_user                           IS '系统用户表；登录凭据统一存 sys_identity';
COMMENT ON COLUMN sys_user.id                        IS '主键ID';
COMMENT ON COLUMN sys_user.account                   IS '登录账号，未删除账号不区分大小写全局唯一';
COMMENT ON COLUMN sys_user.nickname                  IS '用户昵称，前端展示用';
COMMENT ON COLUMN sys_user.real_name                 IS '真实姓名';
COMMENT ON COLUMN sys_user.email                     IS '电子邮箱';
COMMENT ON COLUMN sys_user.phone                     IS '手机号码';
COMMENT ON COLUMN sys_user.avatar                    IS '头像URL';
COMMENT ON COLUMN sys_user.gender                    IS '0-未知 1-男 2-女';
COMMENT ON COLUMN sys_user.status                    IS '0-禁用 1-启用';
COMMENT ON COLUMN sys_user.last_login_ip             IS '最后登录IP';
COMMENT ON COLUMN sys_user.last_login_time           IS '最后登录时间';
COMMENT ON COLUMN sys_user.last_password_update_time IS '最后修改密码时间，用于强制密码周期校验';
COMMENT ON COLUMN sys_user.password_change_required  IS '是否必须在下次登录后立即改密：1 是 0 否；初始种子凭据或管理员重置后可置 1，改密成功后清除';
COMMENT ON COLUMN sys_user.preferences               IS '个人偏好 JSON 字符串，仅保存用户覆盖值；NULL 表示继承租户或平台默认值';
COMMENT ON COLUMN sys_user.signature_file_id         IS '当前手写签名的文件ID，业务类型 system:signature；更换或删除只改本列，文件保留供审批记录引用；sys_user 不分租户，签名图片存放在平台工作区';
COMMENT ON COLUMN sys_user.created_at                IS '创建时间';
COMMENT ON COLUMN sys_user.created_by                IS '创建人ID';
COMMENT ON COLUMN sys_user.created_by_name           IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user.updated_at                IS '最后更新时间';
COMMENT ON COLUMN sys_user.updated_by                IS '最后更新人ID';
COMMENT ON COLUMN sys_user.updated_by_name           IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user.version                   IS '乐观锁版本号';
COMMENT ON COLUMN sys_user.deleted                   IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_identity
-- ------------------------------------------------------------
CREATE TABLE sys_identity
(
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    identity_type   VARCHAR(32)  NOT NULL,
    identifier      VARCHAR(128) NOT NULL,
    display_name    VARCHAR(128),
    extra           JSONB,
    credential      VARCHAR(256),
    verified_flag   SMALLINT     NOT NULL DEFAULT 0,
    verified_at     TIMESTAMPTZ(6),
    status          SMALLINT     NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_identity_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_identity_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_identity_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_identity_type_identifier
    ON sys_identity (identity_type, identifier)
    WHERE deleted = 0;
CREATE UNIQUE INDEX uk_sys_identity_account_identifier_case_insensitive
    ON sys_identity (LOWER(identifier))
    WHERE identity_type = 'ACCOUNT' AND deleted = 0;
-- 只保存已验证的身份，邮箱存小写、手机号存 E.164 格式；每个用户每种方式只有一个身份
CREATE UNIQUE INDEX uk_sys_identity_user_type
    ON sys_identity (user_id, identity_type)
    WHERE deleted = 0;
COMMENT ON TABLE  sys_identity                 IS '登录身份表，账号/手机号/邮箱等登录方式统一挂到全局用户';
COMMENT ON COLUMN sys_identity.id              IS '主键ID';
COMMENT ON COLUMN sys_identity.user_id         IS '用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_identity.identity_type   IS '登录身份类型：ACCOUNT、EMAIL、PHONE，以及扫码平台 WECOM、FEISHU、DINGTALK';
COMMENT ON COLUMN sys_identity.identifier      IS '登录标识，如账号、手机号、邮箱、第三方 OpenID';
COMMENT ON COLUMN sys_identity.display_name    IS '第三方账号昵称，供个人中心展示；邮箱、手机号为空';
COMMENT ON COLUMN sys_identity.extra           IS '第三方平台附加标识，如 open_id、union_id、corp_id，只用于展示和排查，不参与查询条件';
COMMENT ON COLUMN sys_identity.credential      IS '登录凭据；账号密码使用 BCrypt 哈希，免密身份可为空，不保存明文密码';
COMMENT ON COLUMN sys_identity.verified_flag   IS '是否已验证：0-未验证 1-已验证（手机号/邮箱适用，账号登录恒为 1）';
COMMENT ON COLUMN sys_identity.verified_at     IS '完成验证或绑定的时间';
COMMENT ON COLUMN sys_identity.status          IS '身份状态：0-禁用 1-启用';
COMMENT ON COLUMN sys_identity.created_at      IS '创建时间';
COMMENT ON COLUMN sys_identity.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_identity.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_identity.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_identity.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_identity.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_identity.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_identity.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ============================================================
-- 二、组织架构
-- ============================================================

-- ------------------------------------------------------------
-- sys_org
-- ------------------------------------------------------------
CREATE TABLE sys_org
(
    id                  BIGINT       NOT NULL,
    parent_id           BIGINT       NOT NULL DEFAULT 0,
    ancestors           VARCHAR(512) NOT NULL DEFAULT '0',
    level               INTEGER      NOT NULL DEFAULT 1,
    org_type            SMALLINT     NOT NULL,
    name                VARCHAR(64)  NOT NULL,
    code                VARCHAR(64)  NOT NULL,
    abbr                VARCHAR(32),
    legal_person        VARCHAR(64),
    phone               VARCHAR(32),
    email               VARCHAR(128),
    address             VARCHAR(256),
    tax_code            VARCHAR(64),
    business_license_no VARCHAR(64),
    established_date    DATE,
    website             VARCHAR(256),
    description         VARCHAR(256),
    sort                INTEGER      NOT NULL DEFAULT 0,
    status              SMALLINT     NOT NULL DEFAULT 1,
    tenant_id           BIGINT,
    created_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by          BIGINT,
    created_by_name     VARCHAR(64),
    updated_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by          BIGINT,
    updated_by_name     VARCHAR(64),
    version             INTEGER      NOT NULL DEFAULT 0,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_org_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_org_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_org_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_org_code_platform
    ON sys_org (code)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_org_code_tenant
    ON sys_org (tenant_id, code)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_org_parent_id ON sys_org (parent_id) WHERE deleted = 0;
CREATE INDEX idx_sys_org_tenant_id ON sys_org (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_org                      IS '组织表，统一管理集团/公司';
COMMENT ON COLUMN sys_org.id                   IS '主键ID';
COMMENT ON COLUMN sys_org.parent_id            IS '父节点ID，0=顶级';
COMMENT ON COLUMN sys_org.ancestors            IS '祖先节点ID串，逗号分隔，如 0,1,10，支持快速子树查询与数据权限过滤';
COMMENT ON COLUMN sys_org.level                IS '层级深度，根节点=1';
COMMENT ON COLUMN sys_org.org_type             IS '1-集团/母公司 2-子公司 3-分公司';
COMMENT ON COLUMN sys_org.name                 IS '组织名称';
COMMENT ON COLUMN sys_org.code                 IS '组织编码，平台或各租户内唯一';
COMMENT ON COLUMN sys_org.abbr                 IS '组织简称';
COMMENT ON COLUMN sys_org.legal_person         IS '法定代表人/负责人姓名，集团/公司类型填写';
COMMENT ON COLUMN sys_org.phone                IS '联系电话（组织总机）';
COMMENT ON COLUMN sys_org.email                IS '联系邮箱';
COMMENT ON COLUMN sys_org.address              IS '详细地址';
COMMENT ON COLUMN sys_org.tax_code             IS '统一社会信用代码（纳税人识别号）';
COMMENT ON COLUMN sys_org.business_license_no  IS '营业执照号';
COMMENT ON COLUMN sys_org.established_date     IS '成立日期';
COMMENT ON COLUMN sys_org.website              IS '官方网站';
COMMENT ON COLUMN sys_org.description          IS '组织描述信息';
COMMENT ON COLUMN sys_org.sort                 IS '显示排序，数值越小越靠前';
COMMENT ON COLUMN sys_org.status               IS '0-禁用 1-启用';
COMMENT ON COLUMN sys_org.tenant_id            IS '租户ID；NULL 表示平台级组织，非空表示租户级组织';
COMMENT ON COLUMN sys_org.created_at           IS '创建时间';
COMMENT ON COLUMN sys_org.created_by           IS '创建人ID';
COMMENT ON COLUMN sys_org.created_by_name      IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_org.updated_at           IS '最后更新时间';
COMMENT ON COLUMN sys_org.updated_by           IS '最后更新人ID';
COMMENT ON COLUMN sys_org.updated_by_name      IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_org.version              IS '乐观锁版本号';
COMMENT ON COLUMN sys_org.deleted              IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_dept
-- ------------------------------------------------------------
CREATE TABLE sys_dept
(
    id              BIGINT       NOT NULL,
    org_id          BIGINT       NOT NULL,
    parent_id       BIGINT       NOT NULL DEFAULT 0,
    ancestors       VARCHAR(512) NOT NULL DEFAULT '0',
    level           INTEGER      NOT NULL DEFAULT 1,
    name            VARCHAR(64)  NOT NULL,
    code            VARCHAR(64)  NOT NULL,
    sort            INTEGER      NOT NULL DEFAULT 0,
    status          SMALLINT     NOT NULL DEFAULT 1,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_dept_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_dept_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_dept_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_dept_org_code_platform
    ON sys_dept (org_id, code)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_dept_org_code_tenant
    ON sys_dept (tenant_id, org_id, code)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_dept_org_id    ON sys_dept (org_id)    WHERE deleted = 0;
CREATE INDEX idx_sys_dept_parent_id ON sys_dept (parent_id) WHERE deleted = 0;
CREATE INDEX idx_sys_dept_tenant_id ON sys_dept (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_dept                 IS '部门表，隶属于组织，支持组织内多级树形结构';
COMMENT ON COLUMN sys_dept.id              IS '主键ID';
COMMENT ON COLUMN sys_dept.org_id          IS '所属组织ID，关联 sys_org.id';
COMMENT ON COLUMN sys_dept.parent_id       IS '父部门ID，0=同组织内顶级部门';
COMMENT ON COLUMN sys_dept.ancestors       IS '祖先部门ID串，逗号分隔，支持快速子树查询';
COMMENT ON COLUMN sys_dept.level           IS '层级深度，同组织内根部门=1';
COMMENT ON COLUMN sys_dept.name            IS '部门名称';
COMMENT ON COLUMN sys_dept.code            IS '部门编码，组织内唯一，按平台或租户隔离';
COMMENT ON COLUMN sys_dept.sort            IS '显示排序，数值越小越靠前';
COMMENT ON COLUMN sys_dept.status          IS '0-禁用 1-启用';
COMMENT ON COLUMN sys_dept.tenant_id       IS '租户ID；NULL 表示平台级部门，非空表示租户级部门';
COMMENT ON COLUMN sys_dept.created_at      IS '创建时间';
COMMENT ON COLUMN sys_dept.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_dept.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_dept.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_dept.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_dept.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_dept.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_dept.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_position
-- ------------------------------------------------------------
CREATE TABLE sys_position
(
    id              BIGINT       NOT NULL,
    name            VARCHAR(64)  NOT NULL,
    code            VARCHAR(64)  NOT NULL,
    abbr            VARCHAR(32),
    description     VARCHAR(256),
    sort            INTEGER      NOT NULL DEFAULT 0,
    status          SMALLINT     NOT NULL DEFAULT 1,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_position_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_position_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_position_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_position_code_platform
    ON sys_position (code)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_position_code_tenant
    ON sys_position (tenant_id, code)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_position_tenant_id ON sys_position (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_position                 IS '岗位表，通过 sys_dept_position 关联到部门';
COMMENT ON COLUMN sys_position.id              IS '主键ID';
COMMENT ON COLUMN sys_position.name            IS '岗位名称';
COMMENT ON COLUMN sys_position.code            IS '岗位编码，平台或各租户内唯一';
COMMENT ON COLUMN sys_position.abbr            IS '岗位简称';
COMMENT ON COLUMN sys_position.description     IS '岗位描述信息';
COMMENT ON COLUMN sys_position.sort            IS '显示排序，数值越小越靠前';
COMMENT ON COLUMN sys_position.status          IS '0-禁用 1-启用';
COMMENT ON COLUMN sys_position.tenant_id       IS '租户ID；NULL 表示平台级岗位，非空表示租户级岗位';
COMMENT ON COLUMN sys_position.created_at      IS '创建时间';
COMMENT ON COLUMN sys_position.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_position.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_position.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_position.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_position.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_position.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_position.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ============================================================
-- 三、RBAC
-- ============================================================

-- ------------------------------------------------------------
-- sys_role
-- ------------------------------------------------------------
CREATE TABLE sys_role
(
    id              BIGINT       NOT NULL,
    name            VARCHAR(64)  NOT NULL,
    code            VARCHAR(64)  NOT NULL,
    description     VARCHAR(256),
    builtin         SMALLINT     NOT NULL DEFAULT 0,
    sort            INTEGER      NOT NULL DEFAULT 0,
    status          SMALLINT     NOT NULL DEFAULT 1,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_role_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_role_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_role_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_role_code_platform
    ON sys_role (code)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_role_code_tenant
    ON sys_role (tenant_id, code)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_role_tenant_id ON sys_role (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_role                 IS '角色表，一用户可绑定多个角色';
COMMENT ON COLUMN sys_role.id              IS '主键ID';
COMMENT ON COLUMN sys_role.name            IS '角色名称';
COMMENT ON COLUMN sys_role.code            IS '角色编码，平台或各租户内唯一，用于权限标识';
COMMENT ON COLUMN sys_role.description     IS '角色描述信息';
COMMENT ON COLUMN sys_role.builtin         IS '是否系统内置：0-否 1-是（内置角色禁止删除与修改编码）';
COMMENT ON COLUMN sys_role.sort            IS '显示排序，数值越小越靠前';
COMMENT ON COLUMN sys_role.status          IS '0-禁用 1-启用';
COMMENT ON COLUMN sys_role.tenant_id       IS '租户ID；NULL 表示平台角色，非空表示租户角色';
COMMENT ON COLUMN sys_role.created_at      IS '创建时间';
COMMENT ON COLUMN sys_role.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_role.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_role.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_role.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_role.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_role.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_role.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_menu
-- ------------------------------------------------------------
CREATE TABLE sys_menu
(
    id                    BIGINT       NOT NULL,
    parent_id             BIGINT       NOT NULL DEFAULT 0,
    name                  VARCHAR(64)  NOT NULL,
    type                  SMALLINT     NOT NULL,
    i18n_key              VARCHAR(128),
    route_name            VARCHAR(64),
    route_path            VARCHAR(256),
    component             VARCHAR(256),
    icon                  VARCHAR(64),
    visible               SMALLINT     NOT NULL DEFAULT 1,
    keep_alive            SMALLINT     NOT NULL DEFAULT 0,
    link_url              VARCHAR(512),
    iframe_url            VARCHAR(512),
    permission            VARCHAR(512),
    group_label           VARCHAR(128),
    menu_domains          VARCHAR(64)  NOT NULL DEFAULT '[]',
    plugin_id             VARCHAR(64),
    sort                  INTEGER      NOT NULL DEFAULT 0,
    status                SMALLINT     NOT NULL DEFAULT 1,
    created_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by            BIGINT,
    created_by_name       VARCHAR(64),
    updated_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by            BIGINT,
    updated_by_name       VARCHAR(64),
    version               INTEGER      NOT NULL DEFAULT 0,
    deleted               SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_menu_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_menu_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_menu_deleted CHECK (deleted IN (0, 1))
);
CREATE INDEX idx_sys_menu_parent_id ON sys_menu (parent_id) WHERE deleted = 0;
-- 权限标识只要求同一父菜单内唯一，不同菜单可以复用同一标识
CREATE UNIQUE INDEX uk_sys_menu_parent_permission
    ON sys_menu (parent_id, permission)
    WHERE deleted = 0 AND permission IS NOT NULL AND BTRIM(permission) <> '';
COMMENT ON INDEX uk_sys_menu_parent_permission
    IS '同一父节点下权限标识部分唯一索引：仅约束未删除且 permission 非空白的行';
COMMENT ON TABLE  sys_menu                       IS '菜单表，目录(0)/菜单(1)/按钮(2)统一管理';
COMMENT ON COLUMN sys_menu.id                    IS '主键ID';
COMMENT ON COLUMN sys_menu.parent_id             IS '父节点ID，0=顶级';
COMMENT ON COLUMN sys_menu.name                  IS '菜单显示名称';
COMMENT ON COLUMN sys_menu.type                  IS '0-目录 1-菜单 2-按钮';
COMMENT ON COLUMN sys_menu.i18n_key              IS '前端多语言Key';
COMMENT ON COLUMN sys_menu.route_name            IS '路由名称，前端唯一标识，目录/菜单有效';
COMMENT ON COLUMN sys_menu.route_path            IS '路由路径，目录/菜单有效';
COMMENT ON COLUMN sys_menu.component             IS '前端组件路径（相对于 views/），菜单有效';
COMMENT ON COLUMN sys_menu.icon                  IS '图标标识（Lucide 图标名），目录/菜单有效';
COMMENT ON COLUMN sys_menu.visible               IS '是否可见：0-隐藏 1-显示，目录/菜单有效';
COMMENT ON COLUMN sys_menu.keep_alive            IS '路由缓存：0-否 1-是，菜单有效';
COMMENT ON COLUMN sys_menu.link_url              IS '外链跳转地址，菜单有效';
COMMENT ON COLUMN sys_menu.iframe_url            IS 'iframe 嵌入地址，菜单有效';
COMMENT ON COLUMN sys_menu.permission            IS '按钮权限码，如 sys:user:page；多个权限码用逗号分隔';
COMMENT ON COLUMN sys_menu.group_label           IS '顶层菜单分组，对应 menu_group 字典值';
COMMENT ON COLUMN sys_menu.menu_domains          IS '菜单可用域集合（JSON 数组）：1-平台 / 2-租户，可多选；[] 表示任何域都不展示。新增菜单必须显式赋值';
COMMENT ON COLUMN sys_menu.plugin_id             IS '所属前端插件标识（对应 PanovaPlugin.id）；为空表示宿主核心菜单';
COMMENT ON COLUMN sys_menu.sort                  IS '显示排序，数值越小越靠前';
COMMENT ON COLUMN sys_menu.status                IS '0-禁用 1-启用';
COMMENT ON COLUMN sys_menu.created_at            IS '创建时间';
COMMENT ON COLUMN sys_menu.created_by            IS '创建人ID';
COMMENT ON COLUMN sys_menu.created_by_name       IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_menu.updated_at            IS '最后更新时间';
COMMENT ON COLUMN sys_menu.updated_by            IS '最后更新人ID';
COMMENT ON COLUMN sys_menu.updated_by_name       IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_menu.version               IS '乐观锁版本号';
COMMENT ON COLUMN sys_menu.deleted               IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_user_org
-- ------------------------------------------------------------
CREATE TABLE sys_user_org
(
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    org_id          BIGINT       NOT NULL,
    primary_flag    SMALLINT     NOT NULL DEFAULT 0,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_org_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_user_org_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_user_org_platform
    ON sys_user_org (user_id, org_id)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_org_tenant
    ON sys_user_org (tenant_id, user_id, org_id)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_org_primary_platform
    ON sys_user_org (user_id)
    WHERE tenant_id IS NULL AND primary_flag = 1 AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_org_primary_tenant
    ON sys_user_org (tenant_id, user_id)
    WHERE tenant_id IS NOT NULL AND primary_flag = 1 AND deleted = 0;
CREATE INDEX idx_sys_user_org_user_id   ON sys_user_org (user_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_user_org_org_id    ON sys_user_org (org_id)    WHERE deleted = 0;
CREATE INDEX idx_sys_user_org_tenant_id ON sys_user_org (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_user_org                 IS '用户组织关联表';
COMMENT ON COLUMN sys_user_org.id              IS '主键ID';
COMMENT ON COLUMN sys_user_org.user_id         IS '用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_user_org.org_id          IS '组织ID，关联 sys_org.id';
COMMENT ON COLUMN sys_user_org.primary_flag    IS '是否主组织：0-否 1-是，同一用户在平台或各租户内仅允许一条为 1，用于数据权限基准';
COMMENT ON COLUMN sys_user_org.tenant_id       IS '租户ID；与 sys_org.tenant_id 对齐，平台关系为 NULL';
COMMENT ON COLUMN sys_user_org.created_at      IS '创建时间';
COMMENT ON COLUMN sys_user_org.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_user_org.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_org.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_user_org.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_user_org.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_org.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_user_org.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_user_dept
-- ------------------------------------------------------------
CREATE TABLE sys_user_dept
(
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    dept_id         BIGINT       NOT NULL,
    primary_flag    SMALLINT     NOT NULL DEFAULT 0,
    principal_flag  SMALLINT     NOT NULL DEFAULT 0,
    leader_user_ids BIGINT[],
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_dept_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_user_dept_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_user_dept_platform
    ON sys_user_dept (user_id, dept_id)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_dept_tenant
    ON sys_user_dept (tenant_id, user_id, dept_id)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_dept_primary_platform
    ON sys_user_dept (user_id)
    WHERE tenant_id IS NULL AND primary_flag = 1 AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_dept_primary_tenant
    ON sys_user_dept (tenant_id, user_id)
    WHERE tenant_id IS NOT NULL AND primary_flag = 1 AND deleted = 0;
CREATE INDEX idx_sys_user_dept_user_id   ON sys_user_dept (user_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_user_dept_dept_id   ON sys_user_dept (dept_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_user_dept_tenant_id ON sys_user_dept (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_user_dept                 IS '用户部门关联表，负责人状态维护于此';
COMMENT ON COLUMN sys_user_dept.id              IS '主键ID';
COMMENT ON COLUMN sys_user_dept.user_id         IS '用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_user_dept.dept_id         IS '部门ID，关联 sys_dept.id';
COMMENT ON COLUMN sys_user_dept.primary_flag    IS '是否主部门：0-否 1-是，同一用户在平台或各租户内仅允许一条为 1';
COMMENT ON COLUMN sys_user_dept.principal_flag  IS '是否部门负责人：0-否 1-是，同一部门允许多个负责人';
COMMENT ON COLUMN sys_user_dept.leader_user_ids IS '该用户在本部门的直属上级用户ID列表，可设置多人；兼职多个部门时每个部门各自设置';
COMMENT ON COLUMN sys_user_dept.tenant_id       IS '租户ID；与 sys_dept.tenant_id 对齐，平台关系为 NULL';
COMMENT ON COLUMN sys_user_dept.created_at      IS '创建时间';
COMMENT ON COLUMN sys_user_dept.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_user_dept.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_dept.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_user_dept.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_user_dept.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_dept.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_user_dept.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_user_position
-- ------------------------------------------------------------
CREATE TABLE sys_user_position
(
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    position_id     BIGINT       NOT NULL,
    dept_id         BIGINT,
    primary_flag    SMALLINT     NOT NULL DEFAULT 0,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_position_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_user_position_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_user_position_platform
    ON sys_user_position (user_id, position_id, dept_id)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_position_tenant
    ON sys_user_position (tenant_id, user_id, position_id, dept_id)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_position_primary_platform
    ON sys_user_position (user_id, dept_id)
    WHERE tenant_id IS NULL AND primary_flag = 1 AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_position_primary_tenant
    ON sys_user_position (tenant_id, user_id, dept_id)
    WHERE tenant_id IS NOT NULL AND primary_flag = 1 AND deleted = 0;
CREATE INDEX idx_sys_user_position_position_id ON sys_user_position (position_id) WHERE deleted = 0;
CREATE INDEX idx_sys_user_position_dept_id     ON sys_user_position (dept_id)     WHERE deleted = 0;
CREATE INDEX idx_sys_user_position_tenant_id   ON sys_user_position (tenant_id)   WHERE deleted = 0;
COMMENT ON TABLE  sys_user_position                 IS '用户岗位关联表，记录用户在部门内担任的岗位';
COMMENT ON COLUMN sys_user_position.id              IS '主键ID';
COMMENT ON COLUMN sys_user_position.user_id         IS '用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_user_position.position_id     IS '岗位ID，关联 sys_position.id';
COMMENT ON COLUMN sys_user_position.dept_id         IS '部门ID，标识用户在哪个部门担任该岗位';
COMMENT ON COLUMN sys_user_position.primary_flag    IS '是否主岗位：0-否 1-是，主岗唯一性按 (user_id, dept_id) 维度，同一部门内仅允许一条为 1';
COMMENT ON COLUMN sys_user_position.tenant_id       IS '租户ID；与 sys_position.tenant_id 对齐，平台岗位关系为 NULL';
COMMENT ON COLUMN sys_user_position.created_at      IS '创建时间';
COMMENT ON COLUMN sys_user_position.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_user_position.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_position.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_user_position.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_user_position.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_position.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_user_position.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_user_role
-- ------------------------------------------------------------
CREATE TABLE sys_user_role
(
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    role_id         BIGINT       NOT NULL,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_role_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_user_role_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_user_role_platform
    ON sys_user_role (user_id, role_id)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_role_tenant
    ON sys_user_role (tenant_id, user_id, role_id)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_user_role_user_id   ON sys_user_role (user_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_user_role_role_id   ON sys_user_role (role_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_user_role_tenant_id ON sys_user_role (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_user_role                 IS '用户角色关联表，一用户可拥有多个角色';
COMMENT ON COLUMN sys_user_role.id              IS '主键ID';
COMMENT ON COLUMN sys_user_role.user_id         IS '用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_user_role.role_id         IS '角色ID，关联 sys_role.id';
COMMENT ON COLUMN sys_user_role.tenant_id       IS '租户ID；与 sys_role.tenant_id 对齐，平台角色绑定为 NULL';
COMMENT ON COLUMN sys_user_role.created_at      IS '创建时间';
COMMENT ON COLUMN sys_user_role.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_user_role.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_role.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_user_role.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_user_role.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_role.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_user_role.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_role_menu
-- ------------------------------------------------------------
CREATE TABLE sys_role_menu
(
    id                BIGINT       NOT NULL,
    role_id           BIGINT       NOT NULL,
    menu_id           BIGINT       NOT NULL,
    tenant_id         BIGINT,
    created_at        TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by        BIGINT,
    created_by_name   VARCHAR(64),
    updated_at        TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by        BIGINT,
    updated_by_name   VARCHAR(64),
    version           INTEGER      NOT NULL DEFAULT 0,
    deleted           SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_role_menu_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_role_menu_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_role_menu_platform
    ON sys_role_menu (role_id, menu_id)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_role_menu_tenant
    ON sys_role_menu (tenant_id, role_id, menu_id)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_role_menu_role_id   ON sys_role_menu (role_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_role_menu_menu_id   ON sys_role_menu (menu_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_role_menu_tenant_id ON sys_role_menu (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_role_menu                   IS '角色菜单关联表';
COMMENT ON COLUMN sys_role_menu.id                IS '主键ID';
COMMENT ON COLUMN sys_role_menu.role_id           IS '角色ID，关联 sys_role.id';
COMMENT ON COLUMN sys_role_menu.menu_id           IS '菜单ID，关联 sys_menu.id';
COMMENT ON COLUMN sys_role_menu.tenant_id         IS '租户ID；平台角色授权为 NULL，租户角色授权对应租户';
COMMENT ON COLUMN sys_role_menu.created_at        IS '创建时间';
COMMENT ON COLUMN sys_role_menu.created_by        IS '创建人ID';
COMMENT ON COLUMN sys_role_menu.created_by_name   IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_role_menu.updated_at        IS '最后更新时间';
COMMENT ON COLUMN sys_role_menu.updated_by        IS '最后更新人ID';
COMMENT ON COLUMN sys_role_menu.updated_by_name   IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_role_menu.version           IS '乐观锁版本号';
COMMENT ON COLUMN sys_role_menu.deleted           IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_role_data_rule
-- ------------------------------------------------------------
CREATE TABLE sys_role_data_rule
(
    id            BIGINT       NOT NULL,
    role_id       BIGINT       NOT NULL,
    resource_code VARCHAR(64)  NOT NULL,
    action        VARCHAR(16)  NOT NULL,
    scope_type    VARCHAR(32)  NOT NULL,
    scope_ids     JSONB,
    scope_filter  JSONB,
    tenant_id     BIGINT,
    created_at    TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by    BIGINT,
    created_by_name VARCHAR(64),
    updated_at    TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by    BIGINT,
    updated_by_name VARCHAR(64),
    version       INTEGER      NOT NULL DEFAULT 0,
    deleted       SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_role_data_rule_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_role_data_rule_action
        CHECK (action IN ('READ', 'WRITE')),
    CONSTRAINT ck_sys_role_data_rule_scope_type
        CHECK (scope_type IN (
            'NONE',
            'ALL',
            'ORG',
            'ORG_AND_CHILD',
            'CHILD_ORG',
            'DEPT',
            'DEPT_AND_CHILD',
            'MANAGED_DEPT_AND_CHILD',
            'SELF',
            'SELF_AND_CHILD_ORG',
            'CUSTOM_ORG',
            'CUSTOM_DEPT',
            'CUSTOM_USER',
            'CUSTOM_FILTER'
        )),
    CONSTRAINT ck_sys_role_data_rule_scope_ids
        CHECK (scope_ids IS NULL OR jsonb_typeof(scope_ids) = 'array'),
    CONSTRAINT ck_sys_role_data_rule_scope_filter
        CHECK (scope_filter IS NULL OR jsonb_typeof(scope_filter) = 'object'),
    CONSTRAINT ck_sys_role_data_rule_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_role_data_rule_platform
    ON sys_role_data_rule (role_id, resource_code, action)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_role_data_rule_tenant
    ON sys_role_data_rule (tenant_id, role_id, resource_code, action)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_role_data_rule_role_id   ON sys_role_data_rule (role_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_role_data_rule_tenant_id ON sys_role_data_rule (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_role_data_rule                 IS '角色数据规则表，按资源编码和操作保存行级范围';
COMMENT ON COLUMN sys_role_data_rule.id              IS '主键ID';
COMMENT ON COLUMN sys_role_data_rule.role_id         IS '角色ID，关联 sys_role.id';
COMMENT ON COLUMN sys_role_data_rule.resource_code   IS '数据资源编码，对应 DO 上声明的稳定编码';
COMMENT ON COLUMN sys_role_data_rule.action          IS '操作：READ 约束查询，WRITE 约束更新、删除和创建归属';
COMMENT ON COLUMN sys_role_data_rule.scope_type      IS '结构范围类型；没有规则时运行时按 NONE 处理';
COMMENT ON COLUMN sys_role_data_rule.scope_ids       IS '自定义组织、部门或用户范围的 ID 数组；非自定义范围为 NULL';
COMMENT ON COLUMN sys_role_data_rule.scope_filter    IS '授权时附加的筛选表达式 JSON；未配置时为 NULL';
COMMENT ON COLUMN sys_role_data_rule.tenant_id       IS '租户ID；平台角色规则为 NULL，租户角色规则对应租户';
COMMENT ON COLUMN sys_role_data_rule.created_at      IS '创建时间';
COMMENT ON COLUMN sys_role_data_rule.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_role_data_rule.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_role_data_rule.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_role_data_rule.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_role_data_rule.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_role_data_rule.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_role_data_rule.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_role_field_rule
-- ------------------------------------------------------------
CREATE TABLE sys_role_field_rule
(
    id               BIGINT         NOT NULL,
    role_id          BIGINT         NOT NULL,
    resource_code    VARCHAR(64)    NOT NULL,
    field_key        VARCHAR(64)    NOT NULL,
    permission_level VARCHAR(16)    NOT NULL,
    tenant_id        BIGINT,
    created_at       TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by       BIGINT,
    created_by_name  VARCHAR(64),
    updated_at       TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by       BIGINT,
    updated_by_name  VARCHAR(64),
    version          INTEGER        NOT NULL DEFAULT 0,
    deleted          SMALLINT       NOT NULL DEFAULT 0,
    CONSTRAINT sys_role_field_rule_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_role_field_rule_permission_level
        CHECK (permission_level IN ('EDITABLE', 'READ_ONLY', 'HIDDEN')),
    CONSTRAINT ck_sys_role_field_rule_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_role_field_rule_platform
    ON sys_role_field_rule (role_id, resource_code, field_key)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_role_field_rule_tenant
    ON sys_role_field_rule (tenant_id, role_id, resource_code, field_key)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_role_field_rule_role_id   ON sys_role_field_rule (role_id)   WHERE deleted = 0;
CREATE INDEX idx_sys_role_field_rule_tenant_id ON sys_role_field_rule (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_role_field_rule                  IS '角色字段权限规则表，按资源编码和字段键保存列级可见与编辑权限';
COMMENT ON COLUMN sys_role_field_rule.id               IS '主键ID';
COMMENT ON COLUMN sys_role_field_rule.role_id          IS '角色ID，关联 sys_role.id';
COMMENT ON COLUMN sys_role_field_rule.resource_code    IS '资源编码，对应 VO 上 @FieldPermissionResource 的 resourceCode';
COMMENT ON COLUMN sys_role_field_rule.field_key        IS '受控字段键，对应 VO 上标注 @FieldProtected 的属性名';
COMMENT ON COLUMN sys_role_field_rule.permission_level IS '权限级别：EDITABLE-可编辑 READ_ONLY-只读 HIDDEN-隐藏';
COMMENT ON COLUMN sys_role_field_rule.tenant_id        IS '租户ID；平台角色规则为 NULL，租户角色规则对应租户';
COMMENT ON COLUMN sys_role_field_rule.created_at       IS '创建时间';
COMMENT ON COLUMN sys_role_field_rule.created_by       IS '创建人ID';
COMMENT ON COLUMN sys_role_field_rule.created_by_name  IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_role_field_rule.updated_at       IS '最后更新时间';
COMMENT ON COLUMN sys_role_field_rule.updated_by       IS '最后更新人ID';
COMMENT ON COLUMN sys_role_field_rule.updated_by_name  IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_role_field_rule.version          IS '乐观锁版本号';
COMMENT ON COLUMN sys_role_field_rule.deleted          IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_position_role
-- ------------------------------------------------------------
CREATE TABLE sys_position_role
(
    id              BIGINT       NOT NULL,
    position_id     BIGINT       NOT NULL,
    role_id         BIGINT       NOT NULL,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_position_role_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_position_role_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_position_role_platform
    ON sys_position_role (position_id, role_id)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_position_role_tenant
    ON sys_position_role (tenant_id, position_id, role_id)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_position_role_position_id ON sys_position_role (position_id) WHERE deleted = 0;
CREATE INDEX idx_sys_position_role_role_id     ON sys_position_role (role_id)     WHERE deleted = 0;
CREATE INDEX idx_sys_position_role_tenant_id   ON sys_position_role (tenant_id)   WHERE deleted = 0;
COMMENT ON TABLE  sys_position_role                 IS '岗位角色关联表，按岗位批量下发权限';
COMMENT ON COLUMN sys_position_role.id              IS '主键ID';
COMMENT ON COLUMN sys_position_role.position_id     IS '岗位ID，关联 sys_position.id';
COMMENT ON COLUMN sys_position_role.role_id         IS '角色ID，关联 sys_role.id';
COMMENT ON COLUMN sys_position_role.tenant_id       IS '租户ID；与 sys_position.tenant_id 对齐';
COMMENT ON COLUMN sys_position_role.created_at      IS '创建时间';
COMMENT ON COLUMN sys_position_role.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_position_role.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_position_role.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_position_role.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_position_role.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_position_role.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_position_role.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_dept_position
-- ------------------------------------------------------------
CREATE TABLE sys_dept_position
(
    id              BIGINT       NOT NULL,
    dept_id         BIGINT       NOT NULL,
    position_id     BIGINT       NOT NULL,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_dept_position_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_dept_position_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_dept_position_platform
    ON sys_dept_position (dept_id, position_id)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_dept_position_tenant
    ON sys_dept_position (tenant_id, dept_id, position_id)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_dept_position_dept_id     ON sys_dept_position (dept_id)     WHERE deleted = 0;
CREATE INDEX idx_sys_dept_position_position_id ON sys_dept_position (position_id) WHERE deleted = 0;
CREATE INDEX idx_sys_dept_position_tenant_id   ON sys_dept_position (tenant_id)   WHERE deleted = 0;
COMMENT ON TABLE  sys_dept_position                 IS '部门岗位关联表';
COMMENT ON COLUMN sys_dept_position.id              IS '主键ID';
COMMENT ON COLUMN sys_dept_position.dept_id         IS '部门ID，关联 sys_dept.id';
COMMENT ON COLUMN sys_dept_position.position_id     IS '岗位ID，关联 sys_position.id';
COMMENT ON COLUMN sys_dept_position.tenant_id       IS '租户ID；与 sys_dept.tenant_id 对齐';
COMMENT ON COLUMN sys_dept_position.created_at      IS '创建时间';
COMMENT ON COLUMN sys_dept_position.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_dept_position.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_dept_position.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_dept_position.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_dept_position.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_dept_position.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_dept_position.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ============================================================
-- 四、字典
-- ============================================================

-- ------------------------------------------------------------
-- sys_dict
-- ------------------------------------------------------------
CREATE TABLE sys_dict
(
    id              BIGINT       NOT NULL,
    name            VARCHAR(64)  NOT NULL,
    code            VARCHAR(64)  NOT NULL,
    description     VARCHAR(256),
    builtin         SMALLINT     NOT NULL DEFAULT 0,
    sort            INTEGER      NOT NULL DEFAULT 0,
    status          SMALLINT     NOT NULL DEFAULT 1,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_dict_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_dict_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_dict_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_dict_code_platform
    ON sys_dict (code)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_dict_code_tenant
    ON sys_dict (tenant_id, code)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE INDEX idx_sys_dict_tenant_id ON sys_dict (tenant_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_dict                 IS '字典表，统一管理字典分类';
COMMENT ON COLUMN sys_dict.id              IS '主键ID';
COMMENT ON COLUMN sys_dict.name            IS '字典名称，如"用户性别"';
COMMENT ON COLUMN sys_dict.code            IS '字典编码，平台或各租户内唯一，建议小写下划线，如 user_gender';
COMMENT ON COLUMN sys_dict.description     IS '字典描述';
COMMENT ON COLUMN sys_dict.builtin         IS '是否系统内置：0-否 1-是（内置字典禁止删除与修改编码）';
COMMENT ON COLUMN sys_dict.sort            IS '显示排序，数值越小越靠前';
COMMENT ON COLUMN sys_dict.status          IS '0-禁用 1-启用';
COMMENT ON COLUMN sys_dict.tenant_id       IS '租户ID；NULL 表示平台默认字典，非空表示租户覆盖字典';
COMMENT ON COLUMN sys_dict.created_at      IS '创建时间';
COMMENT ON COLUMN sys_dict.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_dict.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_dict.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_dict.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_dict.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_dict.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_dict.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_dict_item
-- ------------------------------------------------------------
CREATE TABLE sys_dict_item
(
    id              BIGINT       NOT NULL,
    dict_id         BIGINT       NOT NULL,
    dict_code       VARCHAR(64)  NOT NULL,
    label           VARCHAR(64)  NOT NULL,
    value           VARCHAR(64)  NOT NULL,
    description     VARCHAR(256),
    extra           TEXT,
    builtin         SMALLINT     NOT NULL DEFAULT 0,
    sort            INTEGER      NOT NULL DEFAULT 0,
    status          SMALLINT     NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_dict_item_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_dict_item_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_dict_item_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_dict_item_dict_value ON sys_dict_item (dict_id, value) WHERE deleted = 0;
CREATE INDEX idx_sys_dict_item_dict_code        ON sys_dict_item (dict_code)      WHERE deleted = 0;
COMMENT ON TABLE  sys_dict_item                 IS '字典项表，字典明细数据';
COMMENT ON COLUMN sys_dict_item.id              IS '主键ID';
COMMENT ON COLUMN sys_dict_item.dict_id         IS '所属字典ID，关联 sys_dict.id';
COMMENT ON COLUMN sys_dict_item.dict_code       IS '冗余字典编码，提升按 code 查询性能，写入时须保持与 sys_dict.code 一致';
COMMENT ON COLUMN sys_dict_item.label           IS '名称，如"男"；英文名称写在 extra 的 en-US 键';
COMMENT ON COLUMN sys_dict_item.value           IS '字典值（统一字符串存储，前端按需转型）';
COMMENT ON COLUMN sys_dict_item.description     IS '字典项说明，页面上解释该取值的含义；英文说明写在 extra 的 description-en-US 键';
COMMENT ON COLUMN sys_dict_item.extra           IS '扩展 JSON 字符串，前端展示属性（如 en-US、description-en-US、color、icon）';
COMMENT ON COLUMN sys_dict_item.builtin         IS '是否系统内置：0-否 1-是';
COMMENT ON COLUMN sys_dict_item.sort            IS '显示排序，数值越小越靠前';
COMMENT ON COLUMN sys_dict_item.status          IS '0-禁用 1-启用';
COMMENT ON COLUMN sys_dict_item.created_at      IS '创建时间';
COMMENT ON COLUMN sys_dict_item.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_dict_item.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_dict_item.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_dict_item.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_dict_item.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_dict_item.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_dict_item.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ============================================================
-- 五、租户
-- ============================================================

-- ------------------------------------------------------------
-- sys_tenant_plan
-- ------------------------------------------------------------
CREATE TABLE sys_tenant_plan
(
    id              BIGINT NOT NULL PRIMARY KEY,
    code            VARCHAR(64) NOT NULL,
    name            VARCHAR(64) NOT NULL,
    description     VARCHAR(256),
    menu_ids        JSONB NOT NULL DEFAULT '[]'::jsonb,
    quotas          JSONB NOT NULL DEFAULT '{}'::jsonb,
    default_days    INTEGER,
    grace_days      INTEGER NOT NULL DEFAULT 0,
    sort            INTEGER NOT NULL DEFAULT 0,
    status          SMALLINT NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER NOT NULL DEFAULT 0,
    deleted         SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_sys_tenant_plan_menus CHECK (jsonb_typeof(menu_ids) = 'array'),
    CONSTRAINT ck_sys_tenant_plan_days CHECK (default_days IS NULL OR default_days > 0),
    CONSTRAINT ck_sys_tenant_plan_grace CHECK (grace_days BETWEEN 0 AND 3650),
    CONSTRAINT ck_sys_tenant_plan_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_tenant_plan_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_tenant_plan_code ON sys_tenant_plan(code) WHERE deleted = 0;

COMMENT ON TABLE sys_tenant_plan IS '平台租户套餐，菜单作为开通模板，配额按当前配置继承';
COMMENT ON COLUMN sys_tenant_plan.id IS '套餐 ID';
COMMENT ON COLUMN sys_tenant_plan.code IS '套餐编码';
COMMENT ON COLUMN sys_tenant_plan.name IS '套餐名称';
COMMENT ON COLUMN sys_tenant_plan.description IS '套餐说明';
COMMENT ON COLUMN sys_tenant_plan.menu_ids IS '开通菜单模板';
COMMENT ON COLUMN sys_tenant_plan.quotas IS '额度配置，-1 不限、0 无额度、正整数为上限';
COMMENT ON COLUMN sys_tenant_plan.default_days IS '默认有效天数，创建日算第 1 天，为空表示长期';
COMMENT ON COLUMN sys_tenant_plan.grace_days IS '到期后仍可进入的天数';
COMMENT ON COLUMN sys_tenant_plan.sort IS '排序';
COMMENT ON COLUMN sys_tenant_plan.status IS '0 停用，1 启用';
COMMENT ON COLUMN sys_tenant_plan.created_at IS '创建时间';
COMMENT ON COLUMN sys_tenant_plan.created_by IS '创建人 ID';
COMMENT ON COLUMN sys_tenant_plan.created_by_name IS '创建人名称';
COMMENT ON COLUMN sys_tenant_plan.updated_at IS '更新时间';
COMMENT ON COLUMN sys_tenant_plan.updated_by IS '更新人 ID';
COMMENT ON COLUMN sys_tenant_plan.updated_by_name IS '更新人名称';
COMMENT ON COLUMN sys_tenant_plan.version IS '乐观锁版本号';
COMMENT ON COLUMN sys_tenant_plan.deleted IS '逻辑删除标记';

-- ------------------------------------------------------------
-- sys_tenant
-- ------------------------------------------------------------
CREATE TABLE sys_tenant
(
    id                BIGINT       NOT NULL,
    name              VARCHAR(64)  NOT NULL,
    full_name         VARCHAR(128) NOT NULL,
    code              VARCHAR(64)  NOT NULL,
    owner_user_id     BIGINT,
    plan_id           BIGINT       NOT NULL REFERENCES sys_tenant_plan(id),
    quota_overrides   JSONB        NOT NULL DEFAULT '{}'::jsonb,
    expired_date      DATE,
    file_storage_code VARCHAR(64),
    description       VARCHAR(256),
    status            SMALLINT     NOT NULL DEFAULT 1,
    created_at        TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by        BIGINT,
    created_by_name   VARCHAR(64),
    updated_at        TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by        BIGINT,
    updated_by_name   VARCHAR(64),
    version           INTEGER      NOT NULL DEFAULT 0,
    deleted           SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_tenant_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_tenant_status CHECK (status IN (0, 1, 2)),
    CONSTRAINT ck_sys_tenant_quota_overrides CHECK (jsonb_typeof(quota_overrides) = 'object'),
    CONSTRAINT ck_sys_tenant_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_tenant_code
    ON sys_tenant (code)
    WHERE deleted = 0;
CREATE UNIQUE INDEX uk_sys_tenant_name
    ON sys_tenant (name)
    WHERE deleted = 0;
CREATE UNIQUE INDEX uk_sys_tenant_full_name
    ON sys_tenant (full_name)
    WHERE deleted = 0;
CREATE INDEX idx_sys_tenant_plan ON sys_tenant(plan_id) WHERE deleted = 0;
CREATE INDEX idx_sys_tenant_owner_user ON sys_tenant (owner_user_id)            WHERE deleted = 0;
CREATE INDEX idx_sys_tenant_created_at ON sys_tenant (created_at DESC, id DESC) WHERE deleted = 0;
-- 到期租户扫描：TenantExpirationJob 每日按 status=ACTIVE 且 expired_date < 当日扫描
CREATE INDEX idx_sys_tenant_status_expiry ON sys_tenant (status, expired_date) WHERE deleted = 0;
COMMENT ON TABLE  sys_tenant                   IS '租户主档表';
COMMENT ON COLUMN sys_tenant.id                IS '主键ID（雪花算法）';
COMMENT ON COLUMN sys_tenant.name              IS '租户名称（简称），列表与选择器等场景默认展示；deleted=0 范围内唯一';
COMMENT ON COLUMN sys_tenant.full_name         IS '租户全称，用于正式抬头等需要完整名称的场景；deleted=0 范围内唯一';
COMMENT ON COLUMN sys_tenant.code              IS '租户编码，全局唯一（部分唯一索引：deleted=0）';
COMMENT ON COLUMN sys_tenant.owner_user_id     IS '租户所有者用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_tenant.plan_id           IS '关联套餐 ID，套餐菜单只在开通或主动重置时应用';
COMMENT ON COLUMN sys_tenant.quota_overrides   IS '单独配额，缺少 key 继承套餐，-1 不限，0 无额度，不接受 null';
COMMENT ON COLUMN sys_tenant.expired_date      IS '租户到期日期，NULL 表示无期限';
COMMENT ON COLUMN sys_tenant.file_storage_code IS '新上传文件使用的存储编码，关联 sys_file_storage.code；为空时使用平台默认存储。修改后不迁移已有文件，读取已有文件仍按 sys_file.storage_code';
COMMENT ON COLUMN sys_tenant.description       IS '租户描述信息';
COMMENT ON COLUMN sys_tenant.status            IS '租户生命周期：1-ACTIVE 启用 0-DISABLED 禁用 2-ARCHIVED 归档';
COMMENT ON COLUMN sys_tenant.created_at        IS '创建时间';
COMMENT ON COLUMN sys_tenant.created_by        IS '创建人ID';
COMMENT ON COLUMN sys_tenant.created_by_name   IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_tenant.updated_at        IS '最后更新时间';
COMMENT ON COLUMN sys_tenant.updated_by        IS '最后更新人ID';
COMMENT ON COLUMN sys_tenant.updated_by_name   IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_tenant.version           IS '乐观锁版本号';
COMMENT ON COLUMN sys_tenant.deleted           IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_tenant_user
-- ------------------------------------------------------------
CREATE TABLE sys_tenant_user
(
    id                  BIGINT       NOT NULL,
    user_id             BIGINT       NOT NULL,
    status              SMALLINT     NOT NULL DEFAULT 1,
    join_source         SMALLINT     NOT NULL DEFAULT 0,
    current_org_id      BIGINT,
    current_dept_id     BIGINT,
    current_position_id BIGINT,
    tenant_id           BIGINT       NOT NULL,
    created_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by          BIGINT,
    created_by_name     VARCHAR(64),
    updated_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by          BIGINT,
    updated_by_name     VARCHAR(64),
    version             INTEGER      NOT NULL DEFAULT 0,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_tenant_user_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_tenant_user_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_tenant_user_join_source CHECK (join_source IN (0, 1, 2)),
    CONSTRAINT ck_sys_tenant_user_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_tenant_user_tenant_user
    ON sys_tenant_user (tenant_id, user_id)
    WHERE deleted = 0;
CREATE INDEX idx_sys_tenant_user_user_id      ON sys_tenant_user (user_id)                        WHERE deleted = 0;
CREATE INDEX idx_sys_tenant_user_current_org  ON sys_tenant_user (tenant_id, current_org_id)      WHERE deleted = 0;
CREATE INDEX idx_sys_tenant_user_current_dept ON sys_tenant_user (tenant_id, current_dept_id)     WHERE deleted = 0;
CREATE INDEX idx_sys_tenant_user_current_pos  ON sys_tenant_user (tenant_id, current_position_id) WHERE deleted = 0;
COMMENT ON TABLE  sys_tenant_user                     IS '租户成员关系表，保存用户在租户内的当前工作上下文';
COMMENT ON COLUMN sys_tenant_user.id                  IS '主键ID';
COMMENT ON COLUMN sys_tenant_user.user_id             IS '用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_tenant_user.status              IS '成员状态：0-禁用 1-启用';
COMMENT ON COLUMN sys_tenant_user.join_source         IS '加入来源：0-CREATED 本租户新建 1-INVITED 受邀加入 2-PLATFORM 平台添加；受邀与平台加入的账号不视为本租户独占账号';
COMMENT ON COLUMN sys_tenant_user.current_org_id      IS '当前工作组织ID，按租户成员独立保存，跨租户切换不继承';
COMMENT ON COLUMN sys_tenant_user.current_dept_id     IS '当前工作部门ID，按租户成员独立保存，跨租户切换不继承';
COMMENT ON COLUMN sys_tenant_user.current_position_id IS '当前工作岗位ID，按租户成员独立保存，跨租户切换不继承';
COMMENT ON COLUMN sys_tenant_user.tenant_id           IS '租户ID，关联 sys_tenant.id';
COMMENT ON COLUMN sys_tenant_user.created_at          IS '创建时间';
COMMENT ON COLUMN sys_tenant_user.created_by          IS '创建人ID';
COMMENT ON COLUMN sys_tenant_user.created_by_name     IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_tenant_user.updated_at          IS '最后更新时间';
COMMENT ON COLUMN sys_tenant_user.updated_by          IS '最后更新人ID';
COMMENT ON COLUMN sys_tenant_user.updated_by_name     IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_tenant_user.version             IS '乐观锁版本号';
COMMENT ON COLUMN sys_tenant_user.deleted             IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_tenant_invitation
-- ------------------------------------------------------------
CREATE TABLE sys_tenant_invitation
(
    id                 BIGINT         NOT NULL,
    invitee_user_id    BIGINT         NOT NULL,
    invitee_identifier VARCHAR(128),
    inviter_user_id    BIGINT         NOT NULL,
    status             SMALLINT       NOT NULL DEFAULT 0,
    expire_at          TIMESTAMPTZ(6) NOT NULL,
    handled_at         TIMESTAMPTZ(6),
    tenant_id          BIGINT         NOT NULL,
    created_at         TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by         BIGINT,
    created_by_name    VARCHAR(64),
    updated_at         TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by         BIGINT,
    updated_by_name    VARCHAR(64),
    version            INTEGER        NOT NULL DEFAULT 0,
    deleted            SMALLINT       NOT NULL DEFAULT 0,
    CONSTRAINT sys_tenant_invitation_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_tenant_invitation_status
        CHECK (status IN (0, 1, 2, 3, 4)),
    CONSTRAINT ck_sys_tenant_invitation_deleted CHECK (deleted IN (0, 1))
);

-- 同一被邀请人在同一租户只允许一条待处理邀请，撤销后才可以再次邀请
CREATE UNIQUE INDEX uk_sys_tenant_invitation_pending
    ON sys_tenant_invitation (tenant_id, invitee_user_id)
    WHERE status = 0 AND deleted = 0;

-- 被邀请人查询自己的待处理邀请
CREATE INDEX idx_sys_tenant_invitation_invitee
    ON sys_tenant_invitation (invitee_user_id, status)
    WHERE deleted = 0;

-- 租户侧查询发出的邀请
CREATE INDEX idx_sys_tenant_invitation_tenant
    ON sys_tenant_invitation (tenant_id, created_at DESC)
    WHERE deleted = 0;

COMMENT ON TABLE  sys_tenant_invitation                    IS '租户邀请表，记录邀请方、被邀请人、状态与有效期；成员关系在受邀人接受后写入 sys_tenant_user';
COMMENT ON COLUMN sys_tenant_invitation.id                 IS '主键ID';
COMMENT ON COLUMN sys_tenant_invitation.invitee_user_id    IS '被邀请人用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_tenant_invitation.invitee_identifier IS '被邀请人脱敏标识（账号、手机号或邮箱脱敏文本），邀请发出时落盘，后续记录仅展示该脱敏值';
COMMENT ON COLUMN sys_tenant_invitation.inviter_user_id    IS '邀请人用户ID，发起邀请的租户管理员或平台管理员';
COMMENT ON COLUMN sys_tenant_invitation.status             IS '邀请状态：0-PENDING 待处理 1-ACCEPTED 已接受 2-REJECTED 已拒绝 3-CANCELED 已撤销 4-EXPIRED 已过期';
COMMENT ON COLUMN sys_tenant_invitation.expire_at          IS '邀请过期时间，过期后不能再接受';
COMMENT ON COLUMN sys_tenant_invitation.handled_at         IS '处理时间，接受、拒绝、撤销或标记过期时写入';
COMMENT ON COLUMN sys_tenant_invitation.tenant_id          IS '租户ID，关联 sys_tenant.id';
COMMENT ON COLUMN sys_tenant_invitation.created_at         IS '创建时间';
COMMENT ON COLUMN sys_tenant_invitation.created_by         IS '创建人ID';
COMMENT ON COLUMN sys_tenant_invitation.created_by_name    IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_tenant_invitation.updated_at         IS '最后更新时间';
COMMENT ON COLUMN sys_tenant_invitation.updated_by         IS '最后更新人ID';
COMMENT ON COLUMN sys_tenant_invitation.updated_by_name    IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_tenant_invitation.version            IS '乐观锁版本号';
COMMENT ON COLUMN sys_tenant_invitation.deleted            IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_tenant_menu
-- ------------------------------------------------------------
CREATE TABLE sys_tenant_menu
(
    id              BIGINT       NOT NULL,
    menu_id         BIGINT       NOT NULL,
    display_name    VARCHAR(64),
    icon_override   VARCHAR(64),
    sort_override   INTEGER,
    visible         SMALLINT     NOT NULL DEFAULT 1,
    tenant_id       BIGINT       NOT NULL,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_tenant_menu_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_tenant_menu_visible CHECK (visible IN (0, 1)),
    CONSTRAINT ck_sys_tenant_menu_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_tenant_menu_tenant_menu
    ON sys_tenant_menu (tenant_id, menu_id)
    WHERE deleted = 0;
CREATE INDEX idx_sys_tenant_menu_menu_id   ON sys_tenant_menu (menu_id)   WHERE deleted = 0;
COMMENT ON TABLE  sys_tenant_menu                 IS '租户菜单开通与覆写表';
COMMENT ON COLUMN sys_tenant_menu.id              IS '主键ID（雪花算法）';
COMMENT ON COLUMN sys_tenant_menu.menu_id         IS '菜单ID，关联 sys_menu.id；该菜单的 menu_domains 须包含 2-TENANT 租户域才可开通';
COMMENT ON COLUMN sys_tenant_menu.display_name    IS '租户级显示名覆写，NULL 表示沿用平台菜单 name';
COMMENT ON COLUMN sys_tenant_menu.icon_override   IS '租户级图标覆写，NULL 表示沿用平台菜单 icon';
COMMENT ON COLUMN sys_tenant_menu.sort_override   IS '租户级排序覆写，NULL 表示沿用平台菜单 sort';
COMMENT ON COLUMN sys_tenant_menu.visible         IS '租户级可见性：0-隐藏 1-显示，默认 1（继承平台 visible 的初始值）';
COMMENT ON COLUMN sys_tenant_menu.tenant_id       IS '租户ID，关联 sys_tenant.id';
COMMENT ON COLUMN sys_tenant_menu.created_at      IS '创建时间';
COMMENT ON COLUMN sys_tenant_menu.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_tenant_menu.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_tenant_menu.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_tenant_menu.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_tenant_menu.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_tenant_menu.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_tenant_menu.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ============================================================
-- 六、会话治理
-- ============================================================

-- ------------------------------------------------------------
-- sys_tenant_usage
-- 月度成功用量高频累加，不绑定数据变更触发器
-- ------------------------------------------------------------
CREATE TABLE sys_tenant_usage
(
    id          BIGINT NOT NULL PRIMARY KEY,
    quota_code  VARCHAR(64) NOT NULL,
    period      VARCHAR(7) NOT NULL,
    used        BIGINT NOT NULL DEFAULT 0,
    tenant_id   BIGINT NOT NULL,
    updated_at  TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_sys_tenant_usage UNIQUE (tenant_id, quota_code, period),
    CONSTRAINT ck_sys_tenant_usage_amount CHECK (used >= 0),
    CONSTRAINT ck_sys_tenant_usage_code CHECK (quota_code IN ('message.sms-monthly', 'message.email-monthly')),
    CONSTRAINT ck_sys_tenant_usage_period CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$')
);
CREATE INDEX idx_sys_tenant_usage_period ON sys_tenant_usage(period);

COMMENT ON TABLE sys_tenant_usage IS '租户月度消息用量，渠道成功受理后累计';
COMMENT ON COLUMN sys_tenant_usage.id IS '主键 ID';
COMMENT ON COLUMN sys_tenant_usage.quota_code IS '配额编码';
COMMENT ON COLUMN sys_tenant_usage.period IS '月份 yyyy-MM';
COMMENT ON COLUMN sys_tenant_usage.used IS '已确认受理的用量';
COMMENT ON COLUMN sys_tenant_usage.tenant_id IS '所属租户 ID';
COMMENT ON COLUMN sys_tenant_usage.updated_at IS '最近更新时间';

-- ------------------------------------------------------------
-- sys_login_session
-- ------------------------------------------------------------
CREATE TABLE sys_login_session
(
    id                    BIGINT       NOT NULL,
    user_id               BIGINT       NOT NULL,
    tenant_user_id        BIGINT,
    context_type          SMALLINT     NOT NULL,
    login_device          VARCHAR(32)  NOT NULL,
    access_token_hash     VARCHAR(128) NOT NULL,
    refresh_token_hash    VARCHAR(128) NOT NULL,
    previous_refresh_hash VARCHAR(128),
    remember_me           SMALLINT     NOT NULL DEFAULT 0,
    client_ip             VARCHAR(64),
    client_region         VARCHAR(128),
    user_agent            VARCHAR(512),
    status                SMALLINT     NOT NULL DEFAULT 1,
    last_active_at        TIMESTAMPTZ(6),
    expired_at            TIMESTAMPTZ(6),
    revoked_at            TIMESTAMPTZ(6),
    revoke_reason         VARCHAR(64),
    tenant_id             BIGINT,
    created_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by            BIGINT,
    created_by_name       VARCHAR(64),
    updated_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by            BIGINT,
    updated_by_name       VARCHAR(64),
    version               INTEGER      NOT NULL DEFAULT 0,
    deleted               SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_login_session_pkey            PRIMARY KEY (id),
    CONSTRAINT ck_sys_login_session_context_type CHECK (context_type IN (1, 2)),
    CONSTRAINT ck_sys_login_session_login_device CHECK (login_device IN ('WEB', 'MOBILE_APP', 'MINI_PROGRAM', 'PDA_APP')),
    CONSTRAINT ck_sys_login_session_remember_me  CHECK (remember_me IN (0, 1)),
    CONSTRAINT ck_sys_login_session_status       CHECK (status IN (0, 1, 2)),
    CONSTRAINT ck_sys_login_session_deleted      CHECK (deleted IN (0, 1))
);

-- access_token_hash 全局唯一：保证同一 Sa-Token token 只对应一条会话记录，便于按 token 反查
CREATE UNIQUE INDEX uk_sys_login_session_access_hash
    ON sys_login_session (access_token_hash)
    WHERE deleted = 0;

-- refresh_token_hash 在 ACTIVE 状态内唯一：刷新令牌轮换后旧记录不再是 ACTIVE，原摘要不再受此唯一约束限制
CREATE UNIQUE INDEX uk_sys_login_session_active_refresh_hash
    ON sys_login_session (refresh_token_hash)
    WHERE deleted = 0 AND status = 1;

-- 重放检测查找入口：按上一个 refresh hash 反查会话族
CREATE INDEX idx_sys_login_session_prev_refresh_hash
    ON sys_login_session (previous_refresh_hash)
    WHERE deleted = 0 AND previous_refresh_hash IS NOT NULL;

CREATE INDEX idx_sys_login_session_user_status   ON sys_login_session (user_id, status)          WHERE deleted = 0;
CREATE INDEX idx_sys_login_session_tenant_status ON sys_login_session (tenant_id, status)        WHERE deleted = 0;
CREATE INDEX idx_sys_login_session_created_at    ON sys_login_session (created_at DESC, id DESC) WHERE deleted = 0;
COMMENT ON TABLE  sys_login_session                       IS '登录会话表，保存令牌哈希、设备信息和会话状态';
COMMENT ON COLUMN sys_login_session.id                    IS '主键ID（雪花算法）';
COMMENT ON COLUMN sys_login_session.user_id               IS '会话所属用户ID，关联 sys_user.id';
COMMENT ON COLUMN sys_login_session.tenant_user_id        IS '会话所属租户成员关系ID，关联 sys_tenant_user.id；平台会话为 NULL';
COMMENT ON COLUMN sys_login_session.context_type          IS '会话上下文类型：1-平台 2-租户，取 WorkspaceType 的 code，登录后不可变';
COMMENT ON COLUMN sys_login_session.login_device          IS '登录端类型：WEB 浏览器 / MOBILE_APP 移动端 / MINI_PROGRAM 小程序 / PDA_APP PDA';
COMMENT ON COLUMN sys_login_session.access_token_hash     IS 'Sa-Token 访问令牌 SHA-256 hex 哈希，明文 token 不入库';
COMMENT ON COLUMN sys_login_session.refresh_token_hash    IS '当前刷新令牌 SHA-256 hex 哈希；旋转后被替换为新 hash';
COMMENT ON COLUMN sys_login_session.previous_refresh_hash IS '上一个刷新令牌 SHA-256 hex 哈希，用于重放检测：旧 hash 再次刷新即视为重放';
COMMENT ON COLUMN sys_login_session.remember_me           IS '是否记住登录：0-否 1-是；仅浏览器端勾选“记住我”且平台允许时为 1，决定刷新令牌按网页端会话时长还是免登录时长续期';
COMMENT ON COLUMN sys_login_session.client_ip             IS '登录时客户端 IP（已剥离端口与 IPv6 zone）';
COMMENT ON COLUMN sys_login_session.client_region         IS '登录时 IP 归属地（ip2region 格式化结果）';
COMMENT ON COLUMN sys_login_session.user_agent            IS '登录时浏览器 User-Agent 原始字符串，限长 512';
COMMENT ON COLUMN sys_login_session.status                IS '会话状态：1-ACTIVE 活跃 0-REVOKED 已吊销 2-EXPIRED 已过期';
COMMENT ON COLUMN sys_login_session.last_active_at        IS '最近一次活跃时间（刷新 / 切换租户 / 显式 ping 时更新）';
COMMENT ON COLUMN sys_login_session.expired_at            IS '会话预计过期时间，按 refresh token TTL 计算；用于过期清理与展示';
COMMENT ON COLUMN sys_login_session.revoked_at            IS '吊销时间，status 非 ACTIVE 时填写';
COMMENT ON COLUMN sys_login_session.revoke_reason         IS '吊销原因：LOGOUT 用户退出 / KICKED 强制下线 / REUSE_DETECTED 检测到刷新令牌复用 / REPLACED 同端新登录顶替 / TENANT_DISABLED 租户被停用 / TENANT_MEMBER_REMOVED 被移出租户 / TENANT_MEMBER_DISABLED 租户内被禁用 / PASSWORD_CHANGED 密码已修改';
COMMENT ON COLUMN sys_login_session.tenant_id             IS '会话所属租户ID，平台会话为 NULL，租户会话为对应 sys_tenant.id';
COMMENT ON COLUMN sys_login_session.created_at            IS '创建时间';
COMMENT ON COLUMN sys_login_session.created_by            IS '创建人ID';
COMMENT ON COLUMN sys_login_session.created_by_name       IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_login_session.updated_at            IS '最后更新时间';
COMMENT ON COLUMN sys_login_session.updated_by            IS '最后更新人ID';
COMMENT ON COLUMN sys_login_session.updated_by_name       IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_login_session.version               IS '乐观锁版本号';
COMMENT ON COLUMN sys_login_session.deleted               IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_impersonation_session
-- ------------------------------------------------------------
CREATE TABLE sys_impersonation_session
(
    id                    BIGINT       NOT NULL,
    token_value_hash      VARCHAR(128) NOT NULL,
    actor_user_id         BIGINT       NOT NULL,
    actor_account         VARCHAR(64),
    actor_real_name       VARCHAR(64),
    target_user_id        BIGINT       NOT NULL,
    target_account        VARCHAR(64),
    target_real_name      VARCHAR(64),
    target_tenant_id      BIGINT       NOT NULL,
    target_tenant_name    VARCHAR(64),
    target_tenant_user_id BIGINT,
    reason                VARCHAR(256) NOT NULL,
    client_ip             VARCHAR(64),
    client_region         VARCHAR(128),
    user_agent            VARCHAR(512),
    status                SMALLINT     NOT NULL DEFAULT 1,
    started_at            TIMESTAMPTZ(6) NOT NULL,
    last_audited_at       TIMESTAMPTZ(6),
    ended_at              TIMESTAMPTZ(6),
    end_reason            VARCHAR(64),
    created_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by            BIGINT,
    created_by_name       VARCHAR(64),
    updated_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by            BIGINT,
    updated_by_name       VARCHAR(64),
    version               INTEGER      NOT NULL DEFAULT 0,
    deleted               SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_impersonation_session_pkey          PRIMARY KEY (id),
    CONSTRAINT ck_sys_impersonation_session_status     CHECK (status IN (0, 1, 2, 3)),
    CONSTRAINT ck_sys_impersonation_session_reason_len CHECK (char_length(reason) BETWEEN 1 AND 256),
    CONSTRAINT ck_sys_impersonation_session_deleted    CHECK (deleted IN (0, 1))
);

-- token_value_hash 全局唯一：保证代入 token 与审计行严格一一对应，便于按当前请求 token 反查
CREATE UNIQUE INDEX uk_sys_impersonation_session_token_hash
    ON sys_impersonation_session (token_value_hash)
    WHERE deleted = 0;

-- 同一发起人同时只能有一条 ACTIVE 记录，数据库约束用于处理并发代入
CREATE UNIQUE INDEX uk_sys_impersonation_session_active_actor
    ON sys_impersonation_session (actor_user_id)
    WHERE deleted = 0 AND status = 1;

CREATE INDEX idx_sys_impersonation_session_actor_started
    ON sys_impersonation_session (actor_user_id, started_at DESC)
    WHERE deleted = 0;
CREATE INDEX idx_sys_impersonation_session_target_tenant
    ON sys_impersonation_session (target_tenant_id, started_at DESC)
    WHERE deleted = 0;
CREATE INDEX idx_sys_impersonation_session_target_user
    ON sys_impersonation_session (target_user_id, started_at DESC)
    WHERE deleted = 0;
CREATE INDEX idx_sys_impersonation_session_started
    ON sys_impersonation_session (started_at DESC, id DESC)
    WHERE deleted = 0;
COMMENT ON TABLE  sys_impersonation_session                       IS '平台代入审计表，记录平台管理员代入租户用户的全过程';
COMMENT ON COLUMN sys_impersonation_session.id                    IS '主键ID（雪花算法）';
COMMENT ON COLUMN sys_impersonation_session.token_value_hash      IS '代入 Access Token 的 SHA-256 hex 哈希；明文 token 不入库';
COMMENT ON COLUMN sys_impersonation_session.actor_user_id         IS '发起代入的平台管理员用户ID';
COMMENT ON COLUMN sys_impersonation_session.actor_account         IS '发起者账号（冗余，避免关联查询）';
COMMENT ON COLUMN sys_impersonation_session.actor_real_name       IS '发起者真实姓名（冗余，便于审计列表直观展示）';
COMMENT ON COLUMN sys_impersonation_session.target_user_id        IS '被代入的目标用户ID';
COMMENT ON COLUMN sys_impersonation_session.target_account        IS '目标账号（冗余）';
COMMENT ON COLUMN sys_impersonation_session.target_real_name      IS '目标真实姓名（冗余）';
COMMENT ON COLUMN sys_impersonation_session.target_tenant_id      IS '目标租户ID（代入必须落在具体租户）';
COMMENT ON COLUMN sys_impersonation_session.target_tenant_name    IS '目标租户名称（冗余）';
COMMENT ON COLUMN sys_impersonation_session.target_tenant_user_id IS '目标用户在目标租户的成员关系ID，关联 sys_tenant_user.id';
COMMENT ON COLUMN sys_impersonation_session.reason                IS '代入理由，必填，1~256 字符';
COMMENT ON COLUMN sys_impersonation_session.client_ip             IS '发起代入时的客户端 IP';
COMMENT ON COLUMN sys_impersonation_session.client_region         IS '发起代入时的 IP 归属地（ip2region 格式化结果）';
COMMENT ON COLUMN sys_impersonation_session.user_agent            IS '发起代入时的浏览器 User-Agent 原文，限长 512';
COMMENT ON COLUMN sys_impersonation_session.status                IS '代入状态：1-ACTIVE 进行中 / 0-ENDED 已退出 / 2-EXPIRED 已过期 / 3-FORCE_REVOKED 平台强制下线；终态不可逆';
COMMENT ON COLUMN sys_impersonation_session.started_at            IS '代入开始时间';
COMMENT ON COLUMN sys_impersonation_session.last_audited_at       IS '代入会话最近一次请求的审计时间';
COMMENT ON COLUMN sys_impersonation_session.ended_at              IS '代入退出时间，status 非 ACTIVE 时填写';
COMMENT ON COLUMN sys_impersonation_session.end_reason            IS '退出原因：LOGOUT 主动退出 / EXPIRED 过期 / FORCE_REVOKED 平台强制下线，与 status 一一对应';
COMMENT ON COLUMN sys_impersonation_session.created_at            IS '创建时间';
COMMENT ON COLUMN sys_impersonation_session.created_by            IS '创建人ID';
COMMENT ON COLUMN sys_impersonation_session.created_by_name       IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_impersonation_session.updated_at            IS '最后更新时间';
COMMENT ON COLUMN sys_impersonation_session.updated_by            IS '最后更新人ID';
COMMENT ON COLUMN sys_impersonation_session.updated_by_name       IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_impersonation_session.version               IS '乐观锁版本号';
COMMENT ON COLUMN sys_impersonation_session.deleted               IS '逻辑删除：0-未删除 1-已删除';

-- ============================================================
-- 七、设置中心
-- ============================================================

-- ------------------------------------------------------------
-- sys_setting_definition
-- ------------------------------------------------------------
CREATE TABLE sys_setting_definition
(
    id              BIGINT       NOT NULL,
    setting_key     VARCHAR(128) NOT NULL,
    setting_group   VARCHAR(64)  NOT NULL,
    sensitive_level SMALLINT     NOT NULL DEFAULT 0,
    default_value   TEXT,
    field_access    TEXT         NOT NULL,
    status          SMALLINT     NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_setting_definition_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_setting_definition_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_setting_definition_sensitive_level CHECK (sensitive_level IN (0, 1)),
    CONSTRAINT ck_sys_setting_definition_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_setting_definition_key
    ON sys_setting_definition (setting_key)
    WHERE deleted = 0;
CREATE INDEX idx_sys_setting_definition_group
    ON sys_setting_definition (setting_group)
    WHERE deleted = 0;
COMMENT ON TABLE  sys_setting_definition                 IS '设置项定义表，应用启动时按代码注册表同步';
COMMENT ON COLUMN sys_setting_definition.id              IS '主键ID';
COMMENT ON COLUMN sys_setting_definition.setting_key     IS '设置组稳定编码，如 system.appearance / security.password_policy';
COMMENT ON COLUMN sys_setting_definition.setting_group   IS '代码级设置分类，如 appearance / security';
COMMENT ON COLUMN sys_setting_definition.sensitive_level IS '安全敏感等级：0-普通 1-安全相关；安全相关缺失或非法时必须按拒绝处理';
COMMENT ON COLUMN sys_setting_definition.default_value   IS '设置组默认值；强类型对象按 JSON 字符串保存，启动期从代码默认值同步';
COMMENT ON COLUMN sys_setting_definition.field_access    IS '字段访问策略 JSON；支持平台专属、租户只读、租户可配置';
COMMENT ON COLUMN sys_setting_definition.status          IS '状态：0-禁用 1-启用';
COMMENT ON COLUMN sys_setting_definition.created_at      IS '创建时间';
COMMENT ON COLUMN sys_setting_definition.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_setting_definition.created_by_name IS '创建人姓名（冗余）';
COMMENT ON COLUMN sys_setting_definition.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_setting_definition.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_setting_definition.updated_by_name IS '最后更新人姓名（冗余）';
COMMENT ON COLUMN sys_setting_definition.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_setting_definition.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_setting_value
-- ------------------------------------------------------------
CREATE TABLE sys_setting_value
(
    id              BIGINT       NOT NULL,
    scope_type      SMALLINT     NOT NULL,
    scope_id        BIGINT       NOT NULL DEFAULT 0,
    setting_key     VARCHAR(128) NOT NULL,
    setting_value   TEXT         NOT NULL,
    status          SMALLINT     NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_setting_value_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_setting_value_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_setting_value_scope_type CHECK (scope_type IN (0, 1)),
    -- scope_type=0 平台取值时 scope_id 固定 0；scope_type=1 租户取值时 scope_id 必须为有效 tenant_id (>0)
    CONSTRAINT ck_sys_setting_value_scope_id_consistency CHECK (
        (scope_type = 0 AND scope_id = 0) OR (scope_type = 1 AND scope_id > 0)
    ),
    CONSTRAINT ck_sys_setting_value_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_setting_value_scope_key
    ON sys_setting_value (scope_type, scope_id, setting_key)
    WHERE deleted = 0;
CREATE INDEX idx_sys_setting_value_key
    ON sys_setting_value (setting_key)
    WHERE deleted = 0;
COMMENT ON TABLE  sys_setting_value                 IS '设置取值表，保存平台级与租户级的实际取值';
COMMENT ON COLUMN sys_setting_value.id              IS '主键ID';
COMMENT ON COLUMN sys_setting_value.scope_type      IS '取值归属：0-平台 1-租户';
COMMENT ON COLUMN sys_setting_value.scope_id        IS '取值归属 ID：平台取值固定 0，租户取值为对应 tenant_id';
COMMENT ON COLUMN sys_setting_value.setting_key     IS '设置项 key，必须在 sys_setting_definition 中存在';
COMMENT ON COLUMN sys_setting_value.setting_value   IS '取值字符串；JSON 类型也按字符串保存';
COMMENT ON COLUMN sys_setting_value.status          IS '取值状态：0-禁用 1-启用';
COMMENT ON COLUMN sys_setting_value.created_at      IS '创建时间';
COMMENT ON COLUMN sys_setting_value.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_setting_value.created_by_name IS '创建人姓名（冗余）';
COMMENT ON COLUMN sys_setting_value.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_setting_value.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_setting_value.updated_by_name IS '最后更新人姓名（冗余）';
COMMENT ON COLUMN sys_setting_value.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_setting_value.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ============================================================
-- 八、表格列布局、筛选与个人工作台
-- ============================================================

-- ------------------------------------------------------------
-- sys_user_table_layout
-- ------------------------------------------------------------
CREATE TABLE sys_user_table_layout
(
    id              BIGINT         NOT NULL,
    user_id         BIGINT         NOT NULL,
    table_key       VARCHAR(128)   NOT NULL,
    layout          TEXT,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER        NOT NULL DEFAULT 0,
    deleted         SMALLINT       NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_table_layout_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_user_table_layout_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_user_table_layout_scope
    ON sys_user_table_layout (user_id, tenant_id, table_key) NULLS NOT DISTINCT
    WHERE deleted = 0;
COMMENT ON TABLE  sys_user_table_layout                 IS '用户表格列布局。每个用户在同一平台或租户工作区对每张表保存一份列顺序、列宽、显隐和固定状态';
COMMENT ON COLUMN sys_user_table_layout.id              IS '主键ID';
COMMENT ON COLUMN sys_user_table_layout.user_id         IS '所属用户，关联 sys_user.id';
COMMENT ON COLUMN sys_user_table_layout.table_key       IS '表格稳定标识，对应前端 tableKey，例如 platform.system.user';
COMMENT ON COLUMN sys_user_table_layout.layout          IS '列布局快照 JSON。整份覆盖写入；重置时置空但保留行以便继续校验版本';
COMMENT ON COLUMN sys_user_table_layout.tenant_id       IS '租户 ID；平台后台为 NULL，租户工作区为具体租户 ID';
COMMENT ON COLUMN sys_user_table_layout.created_at      IS '创建时间';
COMMENT ON COLUMN sys_user_table_layout.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_user_table_layout.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_table_layout.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_user_table_layout.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_user_table_layout.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_table_layout.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_user_table_layout.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_table_filter_field
-- ------------------------------------------------------------
CREATE TABLE sys_table_filter_field
(
    id                  BIGINT       NOT NULL,
    table_key           VARCHAR(128) NOT NULL,
    field_key           VARCHAR(64)  NOT NULL,
    field_name          VARCHAR(64)  NOT NULL,
    i18n_key            VARCHAR(128),
    value_kind          VARCHAR(16)  NOT NULL,
    allowed_operators   JSONB        NOT NULL,
    default_operator    VARCHAR(32)  NOT NULL,
    value_source        VARCHAR(16)  NOT NULL,
    value_source_key    VARCHAR(128),
    filter_active         SMALLINT     NOT NULL DEFAULT 1,
    basic_bar_visible     SMALLINT     NOT NULL DEFAULT 0,
    basic_bar_pinned      SMALLINT     NOT NULL DEFAULT 0,
    query_required        SMALLINT     NOT NULL DEFAULT 0,
    basic_bar_width       SMALLINT     NOT NULL DEFAULT 2,
    basic_bar_max_width   SMALLINT     NOT NULL DEFAULT 2,
    default_value         JSONB,
    display_order         INTEGER      NOT NULL DEFAULT 0,
    submit_target         VARCHAR(16)  NOT NULL DEFAULT 'FILTER',
    created_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by            BIGINT,
    created_by_name       VARCHAR(64),
    updated_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by            BIGINT,
    updated_by_name       VARCHAR(64),
    version               INTEGER      NOT NULL DEFAULT 0,
    deleted               SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_table_filter_field_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_table_filter_field_operators
        CHECK (jsonb_typeof(allowed_operators) = 'array'
            AND jsonb_array_length(allowed_operators) > 0),
    CONSTRAINT ck_sys_table_filter_field_value_source
        CHECK ((value_source = 'NONE' AND value_source_key IS NULL)
            OR (value_source = 'DICT' AND value_source_key IS NOT NULL)),
    CONSTRAINT ck_sys_table_filter_field_query_required
        CHECK (query_required IN (0, 1)),
    CONSTRAINT ck_sys_table_filter_field_basic_bar_width
        CHECK (basic_bar_width IN (1, 2, 3, 4)),
    CONSTRAINT ck_sys_table_filter_field_basic_bar_max_width
        CHECK (basic_bar_max_width IN (1, 2, 3, 4)),
    CONSTRAINT ck_sys_table_filter_field_basic_bar_width_range
        CHECK (basic_bar_width <= basic_bar_max_width),
    CONSTRAINT ck_sys_table_filter_field_submit_target
        CHECK (submit_target IN ('FILTER', 'QUERY')),
    CONSTRAINT ck_sys_table_filter_field_default_value
        CHECK (default_value IS NULL OR jsonb_typeof(default_value) IN
            ('string', 'number', 'boolean', 'array', 'object')),
    CONSTRAINT ck_sys_table_filter_field_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_table_filter_field_table_field
    ON sys_table_filter_field (table_key, field_key)
    WHERE deleted = 0;
CREATE INDEX idx_sys_table_filter_field_runtime
    ON sys_table_filter_field (table_key, filter_active, display_order)
    WHERE deleted = 0;
COMMENT ON TABLE  sys_table_filter_field                         IS '表格筛选字段配置表，保存操作符、展示和启停配置；可用能力由代码注册表限定';
COMMENT ON COLUMN sys_table_filter_field.id                      IS '主键ID';
COMMENT ON COLUMN sys_table_filter_field.table_key               IS '表格稳定标识，对应前端 persistenceKey';
COMMENT ON COLUMN sys_table_filter_field.field_key               IS '候选字段标识，对应 QueryDTO 字段名';
COMMENT ON COLUMN sys_table_filter_field.field_name              IS '页面展示名称';
COMMENT ON COLUMN sys_table_filter_field.i18n_key                IS '前端多语言 Key';
COMMENT ON COLUMN sys_table_filter_field.value_kind              IS '值编辑类型，如 TEXT、OPTION、DATETIME';
COMMENT ON COLUMN sys_table_filter_field.allowed_operators       IS '允许操作符的 JSON 数组，必须是代码能力子集';
COMMENT ON COLUMN sys_table_filter_field.default_operator        IS '新增规则时使用的默认操作符';
COMMENT ON COLUMN sys_table_filter_field.value_source            IS '选项来源：NONE 直接输入，DICT 数据字典';
COMMENT ON COLUMN sys_table_filter_field.value_source_key        IS 'DICT 时为字典编码，NONE 时为空';
COMMENT ON COLUMN sys_table_filter_field.filter_active           IS '是否开放为查询筛选条件：0-否 1-是';
COMMENT ON COLUMN sys_table_filter_field.basic_bar_visible       IS '基础筛选栏是否默认展示该字段控件';
COMMENT ON COLUMN sys_table_filter_field.basic_bar_pinned        IS '基础筛选栏是否不可移除';
COMMENT ON COLUMN sys_table_filter_field.query_required          IS '是否必须提供查询条件：0-否 1-是';
COMMENT ON COLUMN sys_table_filter_field.basic_bar_width         IS '基础筛选栏默认宽度档位，1 到 4';
COMMENT ON COLUMN sys_table_filter_field.basic_bar_max_width     IS '基础筛选栏最大宽度档位，不得小于默认宽度';
COMMENT ON COLUMN sys_table_filter_field.default_value           IS '默认筛选值 JSON；NULL 表示没有默认值';
COMMENT ON COLUMN sys_table_filter_field.display_order           IS '配置列表展示顺序，数值越小越靠前';
COMMENT ON COLUMN sys_table_filter_field.submit_target           IS '提交位置：FILTER 进入筛选表达式，QUERY 进入分页请求体';
COMMENT ON COLUMN sys_table_filter_field.created_at              IS '创建时间';
COMMENT ON COLUMN sys_table_filter_field.created_by              IS '创建人ID';
COMMENT ON COLUMN sys_table_filter_field.created_by_name         IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_table_filter_field.updated_at              IS '最后更新时间';
COMMENT ON COLUMN sys_table_filter_field.updated_by              IS '最后更新人ID';
COMMENT ON COLUMN sys_table_filter_field.updated_by_name         IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_table_filter_field.version                 IS '乐观锁版本号';
COMMENT ON COLUMN sys_table_filter_field.deleted                 IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_user_table_view
-- ------------------------------------------------------------
CREATE TABLE sys_user_table_view
(
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    table_key       VARCHAR(128) NOT NULL,
    name            VARCHAR(64)  NOT NULL,
    view_type       VARCHAR(16)  NOT NULL,
    view_config     JSONB        NOT NULL,
    default_flag    SMALLINT     NOT NULL DEFAULT 0,
    sort            INTEGER      NOT NULL DEFAULT 0,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_table_view_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_user_table_view_type CHECK (view_type IN ('BASIC', 'ADVANCED')),
    CONSTRAINT ck_sys_user_table_view_config CHECK (jsonb_typeof(view_config) = 'object'),
    CONSTRAINT ck_sys_user_table_view_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_user_table_view_name_platform
    ON sys_user_table_view (user_id, table_key, name)
    WHERE tenant_id IS NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_table_view_name_tenant
    ON sys_user_table_view (user_id, tenant_id, table_key, name)
    WHERE tenant_id IS NOT NULL AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_table_view_default_platform
    ON sys_user_table_view (user_id, table_key)
    WHERE tenant_id IS NULL AND default_flag = 1 AND deleted = 0;
CREATE UNIQUE INDEX uk_sys_user_table_view_default_tenant
    ON sys_user_table_view (user_id, tenant_id, table_key)
    WHERE tenant_id IS NOT NULL AND default_flag = 1 AND deleted = 0;
CREATE INDEX idx_sys_user_table_view_list
    ON sys_user_table_view (user_id, tenant_id, table_key, sort)
    WHERE deleted = 0;
COMMENT ON TABLE  sys_user_table_view                 IS '用户保存的基础/高级筛选视图';
COMMENT ON COLUMN sys_user_table_view.id              IS '主键ID';
COMMENT ON COLUMN sys_user_table_view.user_id         IS '保存视图的用户，关联 sys_user.id';
COMMENT ON COLUMN sys_user_table_view.table_key       IS '表格稳定标识，对应前端 persistenceKey';
COMMENT ON COLUMN sys_user_table_view.name            IS '视图名称，同一用户同一表格同一范围内唯一';
COMMENT ON COLUMN sys_user_table_view.view_type       IS 'BASIC 保存扁平 AND 条件和显示字段，ADVANCED 保存完整条件树';
COMMENT ON COLUMN sys_user_table_view.view_config     IS '包含显示字段、筛选条件和排序的 JSON 快照';
COMMENT ON COLUMN sys_user_table_view.default_flag    IS '是否为当前表格的默认视图：0-否 1-是';
COMMENT ON COLUMN sys_user_table_view.sort            IS '视图展示顺序，数值越小越靠前';
COMMENT ON COLUMN sys_user_table_view.tenant_id       IS '租户ID；NULL 表示平台视图，非空表示对应租户视图';
COMMENT ON COLUMN sys_user_table_view.created_at      IS '创建时间';
COMMENT ON COLUMN sys_user_table_view.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_user_table_view.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_table_view.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_user_table_view.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_user_table_view.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_table_view.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_user_table_view.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_user_dashboard_layout
-- 个人界面偏好，按用户、工作区类型与租户各保存一份，不绑定数据变更触发器
-- ------------------------------------------------------------
CREATE TABLE sys_user_dashboard_layout
(
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    workspace_type  SMALLINT     NOT NULL,
    layout_config   JSONB,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_dashboard_layout_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_user_dashboard_layout_workspace_type CHECK (workspace_type IN (1, 2)),
    CONSTRAINT ck_sys_user_dashboard_layout_deleted CHECK (deleted IN (0, 1))
);
-- 布局保存走 ON CONFLICT 覆盖写入，冲突目标与本索引表达式保持一致；平台后台 tenant_id 为 NULL，按 0 参与唯一判断
CREATE UNIQUE INDEX uk_sys_user_dashboard_layout_user_workspace
    ON sys_user_dashboard_layout (user_id, workspace_type, COALESCE(tenant_id, 0))
    WHERE deleted = 0;
COMMENT ON TABLE  sys_user_dashboard_layout                 IS '用户个人工作台卡片布局，按用户、工作区与租户独立保存';
COMMENT ON COLUMN sys_user_dashboard_layout.id              IS '主键ID';
COMMENT ON COLUMN sys_user_dashboard_layout.user_id         IS '所属用户，关联 sys_user.id';
COMMENT ON COLUMN sys_user_dashboard_layout.workspace_type  IS '工作区类型：1-平台后台 2-租户工作区';
COMMENT ON COLUMN sys_user_dashboard_layout.layout_config   IS '工作台卡片有序布局（JSON 数组，每项含 widgetKey、visible、span）；重置时置空但保留行';
COMMENT ON COLUMN sys_user_dashboard_layout.tenant_id       IS '租户ID；平台后台为 NULL';
COMMENT ON COLUMN sys_user_dashboard_layout.created_at      IS '创建时间';
COMMENT ON COLUMN sys_user_dashboard_layout.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_user_dashboard_layout.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_dashboard_layout.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_user_dashboard_layout.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_user_dashboard_layout.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_user_dashboard_layout.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_user_dashboard_layout.deleted         IS '逻辑删除：0-未删除 1-已删除';

-- ============================================================
-- 九、日志表与数据变更捕获
-- 日志表按 recorded_at 分区，分区边界使用 UTC；有界分区由 LogPartitionInitializer 创建
-- 首次安装先创建函数，再绑定触发器；后续函数更新由 R__log_data_change_capture.sql 维护
-- ============================================================

SET LOCAL TIME ZONE 'UTC';

-- ---------- log_operation：操作日志（月分区） ----------
CREATE TABLE log_operation
(
    id                  UUID NOT NULL,
    occurred_at         TIMESTAMPTZ(6) NOT NULL,
    recorded_at         TIMESTAMPTZ(6) NOT NULL,
    trace_id            VARCHAR(32),
    tenant_id           BIGINT,
    actor_id            BIGINT,
    actor_name          VARCHAR(128),
    source              VARCHAR(16) NOT NULL,
    biz_id              VARCHAR(128),
    biz_no              VARCHAR(128),
    operation_type      VARCHAR(32) NOT NULL,
    content             TEXT NOT NULL,
    reason              TEXT,
    extra               JSONB NOT NULL DEFAULT '{}'::jsonb,
    api_log_id          UUID,
    context             JSONB NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT log_operation_pkey PRIMARY KEY (recorded_at, id),
    CONSTRAINT ck_log_operation_type
        CHECK (operation_type IN ('CREATE', 'UPDATE', 'DELETE', 'EXECUTE', 'EXPORT', 'FILE_UPLOAD', 'FILE_REMOVE')),
    CONSTRAINT ck_log_operation_source CHECK (source IN ('WEB', 'API', 'JOB', 'SYSTEM', 'DATABASE'))
) PARTITION BY RANGE (recorded_at);
CREATE INDEX idx_log_operation_tenant_recorded ON log_operation (tenant_id, recorded_at);
CREATE INDEX idx_log_operation_trace ON log_operation (trace_id);
CREATE INDEX idx_log_operation_biz ON log_operation (tenant_id, biz_id, recorded_at);
CREATE INDEX idx_log_operation_api ON log_operation (api_log_id);
CREATE TABLE log_operation_default PARTITION OF log_operation DEFAULT;
COMMENT ON TABLE log_operation_default IS '操作日志默认分区';

COMMENT ON TABLE log_operation IS '操作日志';
COMMENT ON COLUMN log_operation.id IS '日志 ID';
COMMENT ON COLUMN log_operation.occurred_at IS '操作记录时间';
COMMENT ON COLUMN log_operation.recorded_at IS '日志形成时间';
COMMENT ON COLUMN log_operation.trace_id IS '执行链路标识';
COMMENT ON COLUMN log_operation.tenant_id IS '所属租户 ID，为空表示平台日志';
COMMENT ON COLUMN log_operation.actor_id IS '操作人 ID';
COMMENT ON COLUMN log_operation.actor_name IS '操作人姓名';
COMMENT ON COLUMN log_operation.source IS '执行来源';
COMMENT ON COLUMN log_operation.biz_id IS '业务对象 ID';
COMMENT ON COLUMN log_operation.biz_no IS '业务单号';
COMMENT ON COLUMN log_operation.operation_type IS '操作类型：CREATE-创建 UPDATE-修改 DELETE-删除 EXECUTE-不修改数据本身的动作，如发布、发送、重试 EXPORT-数据外流，如下载、分享、导出 FILE_UPLOAD-上传附件 FILE_REMOVE-删除附件';
COMMENT ON COLUMN log_operation.content IS '操作内容';
COMMENT ON COLUMN log_operation.reason IS '操作原因或意见';
COMMENT ON COLUMN log_operation.extra IS '操作附加数据，结构按 operation_type 区分：附件类为 {"files":[{"id":"…","name":"…"}]}，下载、分享附件记录文件 ID 和文件名，下载任务产物记录任务 ID，其他操作为空对象';
COMMENT ON COLUMN log_operation.api_log_id IS '关联的入站接口日志 ID';
COMMENT ON COLUMN log_operation.context IS '执行上下文';

-- ---------- log_data_change：数据变更（月分区） ----------
CREATE TABLE log_data_change
(
    id             UUID           NOT NULL,
    occurred_at    TIMESTAMPTZ(6) NOT NULL,
    recorded_at    TIMESTAMPTZ(6) NOT NULL,
    trace_id       VARCHAR(32),
    tenant_id      BIGINT,
    actor_id       BIGINT,
    actor_name     VARCHAR(128),
    source         VARCHAR(16)    NOT NULL,
    client_ip      INET,
    client_region  TEXT,
    table_name     VARCHAR(64)    NOT NULL,
    row_id         VARCHAR(128)   NOT NULL,
    change_kind    VARCHAR(8)     NOT NULL,
    changed_fields TEXT[]         NOT NULL,
    changes        JSONB          NOT NULL,
    context        JSONB          NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT log_data_change_pkey PRIMARY KEY (recorded_at, id),
    CONSTRAINT ck_log_data_change_source
        CHECK (source IN ('WEB', 'API', 'JOB', 'SYSTEM', 'DATABASE')),
    CONSTRAINT ck_log_data_change_kind CHECK (change_kind IN ('INSERT', 'UPDATE', 'DELETE'))
) PARTITION BY RANGE (recorded_at);
CREATE INDEX idx_log_data_change_tenant_recorded ON log_data_change (tenant_id, recorded_at);
CREATE INDEX idx_log_data_change_trace ON log_data_change (trace_id);
CREATE INDEX idx_log_data_change_row ON log_data_change (table_name, row_id, recorded_at);
CREATE INDEX idx_log_data_change_row_id ON log_data_change (row_id, recorded_at);
CREATE TABLE log_data_change_default PARTITION OF log_data_change DEFAULT;
COMMENT ON TABLE log_data_change_default IS '数据变更日志默认分区';

COMMENT ON TABLE  log_data_change                IS '数据变更日志';
COMMENT ON COLUMN log_data_change.id             IS '主键，UUIDv7';
COMMENT ON COLUMN log_data_change.occurred_at    IS '事件发生时间';
COMMENT ON COLUMN log_data_change.recorded_at    IS '形成记录时间，分区键';
COMMENT ON COLUMN log_data_change.trace_id       IS '一次执行的关联键';
COMMENT ON COLUMN log_data_change.tenant_id      IS '归属租户';
COMMENT ON COLUMN log_data_change.actor_id       IS '真实操作人';
COMMENT ON COLUMN log_data_change.actor_name     IS '操作人姓名快照';
COMMENT ON COLUMN log_data_change.source         IS '来源：WEB / API / JOB / SYSTEM / DATABASE';
COMMENT ON COLUMN log_data_change.client_ip      IS '来源 IP，取 app.log_context.clientIp；非法或不存在则为空';
COMMENT ON COLUMN log_data_change.client_region  IS 'IP 归属地';
COMMENT ON COLUMN log_data_change.table_name     IS '物理表名';
COMMENT ON COLUMN log_data_change.row_id         IS '主键值文本';
COMMENT ON COLUMN log_data_change.change_kind    IS '变更类型：INSERT / UPDATE / DELETE，逻辑删除按 DELETE 记录';
COMMENT ON COLUMN log_data_change.changed_fields IS '变化列名';
COMMENT ON COLUMN log_data_change.changes        IS '变化明细：[{field, value_type, before, after, before_present, after_present, masked}]';
COMMENT ON COLUMN log_data_change.context        IS '执行上下文 JSON，附加数据库执行角色 dbUser、登录角色 dbSessionUser 和连接名 dbApplication';

-- ---------- log_api：接口日志（日分区） ----------
CREATE TABLE log_api
(
    id                  UUID NOT NULL,
    occurred_at         TIMESTAMPTZ(6) NOT NULL,
    recorded_at         TIMESTAMPTZ(6) NOT NULL,
    trace_id            VARCHAR(32),
    tenant_id           BIGINT,
    actor_id            BIGINT,
    actor_name          VARCHAR(128),
    source              VARCHAR(16) NOT NULL,
    client_ip           INET,
    client_region       TEXT,
    action_name         VARCHAR(128),
    permission_codes    JSONB NOT NULL DEFAULT '[]'::jsonb,
    direction           VARCHAR(8) NOT NULL,
    started_at          TIMESTAMPTZ(6) NOT NULL,
    method              VARCHAR(8) NOT NULL,
    path                TEXT NOT NULL,
    route               VARCHAR(512),
    peer                TEXT,
    http_status         SMALLINT,
    biz_code            VARCHAR(16),
    result              VARCHAR(16) NOT NULL,
    duration_ms         INTEGER,
    request_headers     JSONB NOT NULL DEFAULT '{}'::jsonb,
    query_params        JSONB NOT NULL DEFAULT '{}'::jsonb,
    request_body        TEXT,
    response_headers    JSONB NOT NULL DEFAULT '{}'::jsonb,
    response_body       TEXT,
    capture             JSONB NOT NULL DEFAULT '{}'::jsonb,
    context             JSONB NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT log_api_pkey PRIMARY KEY (recorded_at, id),
    CONSTRAINT ck_log_api_source CHECK (source IN ('WEB', 'API', 'JOB', 'SYSTEM', 'DATABASE')),
    CONSTRAINT ck_log_api_direction CHECK (direction IN ('INBOUND', 'OUTBOUND')),
    CONSTRAINT ck_log_api_result CHECK (result IN ('SUCCESS', 'REJECTED', 'FAILURE', 'UNKNOWN', 'CANCELLED'))
) PARTITION BY RANGE (recorded_at);
CREATE INDEX idx_log_api_tenant_recorded ON log_api (tenant_id, recorded_at);
CREATE INDEX idx_log_api_trace ON log_api (trace_id);
CREATE TABLE log_api_default PARTITION OF log_api DEFAULT;
COMMENT ON TABLE log_api_default IS '接口日志默认分区';

COMMENT ON TABLE log_api IS '接口日志';
COMMENT ON COLUMN log_api.id IS '日志 ID';
COMMENT ON COLUMN log_api.occurred_at IS '请求结束时间';
COMMENT ON COLUMN log_api.recorded_at IS '日志形成时间';
COMMENT ON COLUMN log_api.trace_id IS '执行链路标识';
COMMENT ON COLUMN log_api.tenant_id IS '所属租户 ID，为空表示平台日志';
COMMENT ON COLUMN log_api.actor_id IS '操作人 ID';
COMMENT ON COLUMN log_api.actor_name IS '操作人姓名';
COMMENT ON COLUMN log_api.source IS '执行来源';
COMMENT ON COLUMN log_api.client_ip IS '客户端 IP';
COMMENT ON COLUMN log_api.client_region IS '客户端 IP 归属地';
COMMENT ON COLUMN log_api.action_name IS '接口名称';
COMMENT ON COLUMN log_api.permission_codes IS '接口权限码列表';
COMMENT ON COLUMN log_api.direction IS '调用方向：入站、出站';
COMMENT ON COLUMN log_api.started_at IS '请求开始时间';
COMMENT ON COLUMN log_api.method IS 'HTTP 请求方法';
COMMENT ON COLUMN log_api.path IS '请求路径，不含查询参数';
COMMENT ON COLUMN log_api.route IS '匹配的接口路由';
COMMENT ON COLUMN log_api.peer IS '出站调用的目标地址';
COMMENT ON COLUMN log_api.http_status IS 'HTTP 响应状态码';
COMMENT ON COLUMN log_api.biz_code IS '业务响应码';
COMMENT ON COLUMN log_api.result IS '接口调用结果';
COMMENT ON COLUMN log_api.duration_ms IS '请求处理耗时，单位毫秒';
COMMENT ON COLUMN log_api.request_headers IS '脱敏后的请求头';
COMMENT ON COLUMN log_api.query_params IS '脱敏后的查询参数';
COMMENT ON COLUMN log_api.request_body IS '脱敏后的请求正文';
COMMENT ON COLUMN log_api.response_headers IS '脱敏后的响应头';
COMMENT ON COLUMN log_api.response_body IS '脱敏后的响应正文';
COMMENT ON COLUMN log_api.capture IS '请求与响应的采集状态';
COMMENT ON COLUMN log_api.context IS '执行上下文';

-- ---------- log_exception：异常日志（日分区） ----------
CREATE TABLE log_exception
(
    id              UUID           NOT NULL,
    occurred_at     TIMESTAMPTZ(6) NOT NULL,
    recorded_at     TIMESTAMPTZ(6) NOT NULL,
    trace_id        VARCHAR(32),
    tenant_id       BIGINT,
    actor_id        BIGINT,
    actor_name      VARCHAR(128),
    source          VARCHAR(16)    NOT NULL,
    client_ip       INET,
    client_region   TEXT,
    module          VARCHAR(32)    NOT NULL,
    exception_type  VARCHAR(16)    NOT NULL,
    error_code      VARCHAR(16),
    exception_class VARCHAR(256)   NOT NULL,
    root_class      VARCHAR(256),
    message         TEXT           NOT NULL,
    stack_trace     TEXT,
    fingerprint     CHAR(64)       NOT NULL,
    context         JSONB          NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT log_exception_pkey PRIMARY KEY (recorded_at, id),
    CONSTRAINT ck_log_exception_source
        CHECK (source IN ('WEB', 'API', 'JOB', 'SYSTEM', 'DATABASE')),
    CONSTRAINT ck_log_exception_type
        CHECK (exception_type IN ('DEPENDENCY', 'BUG', 'UNEXPECTED', 'AUTHENTICATION', 'AUTHORIZATION', 'BUSINESS', 'VALIDATION'))
) PARTITION BY RANGE (recorded_at);
CREATE INDEX idx_log_exception_tenant_recorded ON log_exception (tenant_id, recorded_at);
CREATE INDEX idx_log_exception_trace ON log_exception (trace_id);
CREATE INDEX idx_log_exception_fingerprint ON log_exception (fingerprint, recorded_at);
CREATE INDEX idx_log_exception_type ON log_exception (exception_type, recorded_at);
CREATE TABLE log_exception_default PARTITION OF log_exception DEFAULT;
COMMENT ON TABLE log_exception_default IS '异常日志默认分区';

COMMENT ON TABLE  log_exception                 IS '异常日志';
COMMENT ON COLUMN log_exception.id              IS '主键，UUIDv7';
COMMENT ON COLUMN log_exception.occurred_at     IS '事件发生时间';
COMMENT ON COLUMN log_exception.recorded_at     IS '形成记录时间，分区键';
COMMENT ON COLUMN log_exception.trace_id        IS '一次执行的关联键';
COMMENT ON COLUMN log_exception.tenant_id       IS '归属租户';
COMMENT ON COLUMN log_exception.actor_id        IS '真实操作人';
COMMENT ON COLUMN log_exception.actor_name      IS '操作人姓名快照';
COMMENT ON COLUMN log_exception.source          IS '来源：WEB / API / JOB / SYSTEM / DATABASE';
COMMENT ON COLUMN log_exception.client_ip       IS '来源 IP';
COMMENT ON COLUMN log_exception.client_region   IS 'IP 归属地';
COMMENT ON COLUMN log_exception.module          IS '模块，取异常栈帧中首个业务模块名，如 system、sales；不在业务模块时为 infrastructure';
COMMENT ON COLUMN log_exception.exception_type  IS '异常类型：DEPENDENCY / BUG / UNEXPECTED / AUTHENTICATION / AUTHORIZATION / BUSINESS / VALIDATION';
COMMENT ON COLUMN log_exception.error_code      IS '错误码';
COMMENT ON COLUMN log_exception.exception_class IS '异常类全名';
COMMENT ON COLUMN log_exception.root_class      IS '根因异常类全名';
COMMENT ON COLUMN log_exception.message         IS '异常消息，脱敏，最长 8 KiB';
COMMENT ON COLUMN log_exception.stack_trace     IS '堆栈，最长 64 KiB，超出保留头尾';
COMMENT ON COLUMN log_exception.fingerprint     IS '问题指纹，SHA-256 十六进制';
COMMENT ON COLUMN log_exception.context         IS '异常上下文 JSON，包含发生位置、处理状态、堆栈截断和业务关联信息';

-- ---------- log_login：登录日志（月分区） ----------
CREATE TABLE log_login
(
    id                       UUID           NOT NULL,
    occurred_at              TIMESTAMPTZ(6) NOT NULL,
    recorded_at              TIMESTAMPTZ(6) NOT NULL,
    trace_id                 VARCHAR(32),
    tenant_id                BIGINT,
    actor_id                 BIGINT,
    actor_name               VARCHAR(128),
    source                   VARCHAR(16)    NOT NULL,
    client_ip                INET,
    client_region            TEXT,
    session_id               BIGINT,
    user_id                  BIGINT,
    account                  VARCHAR(128),
    action                   VARCHAR(32)    NOT NULL,
    result                   VARCHAR(16)    NOT NULL,
    error_code               VARCHAR(16),
    user_agent               TEXT,
    login_device             VARCHAR(32),
    impersonation_session_id BIGINT,
    context                  JSONB          NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT log_login_pkey PRIMARY KEY (recorded_at, id),
    CONSTRAINT ck_log_login_source
        CHECK (source IN ('WEB', 'API', 'JOB', 'SYSTEM', 'DATABASE')),
    CONSTRAINT ck_log_login_action
        CHECK (action IN ('LOGIN', 'REFRESH', 'SWITCH_TENANT', 'LOGOUT', 'REVOKE', 'EXPIRE', 'TOKEN_REUSE',
                          'IMPERSONATE_START', 'IMPERSONATE_END')),
    CONSTRAINT ck_log_login_result CHECK (result IN ('SUCCESS', 'REJECTED', 'FAILURE')),
    CONSTRAINT ck_log_login_device
        CHECK (login_device IS NULL OR login_device IN ('WEB', 'MOBILE_APP', 'MINI_PROGRAM', 'PDA_APP'))
) PARTITION BY RANGE (recorded_at);
CREATE INDEX idx_log_login_tenant_recorded ON log_login (tenant_id, recorded_at);
CREATE INDEX idx_log_login_trace ON log_login (trace_id);
CREATE TABLE log_login_default PARTITION OF log_login DEFAULT;
COMMENT ON TABLE log_login_default IS '登录日志默认分区';

COMMENT ON TABLE  log_login                          IS '登录日志';
COMMENT ON COLUMN log_login.id                       IS '主键，UUIDv7';
COMMENT ON COLUMN log_login.occurred_at              IS '事件发生时间';
COMMENT ON COLUMN log_login.recorded_at              IS '形成记录时间，分区键';
COMMENT ON COLUMN log_login.trace_id                 IS '一次执行的关联键';
COMMENT ON COLUMN log_login.tenant_id                IS '归属租户';
COMMENT ON COLUMN log_login.actor_id                 IS '真实操作人';
COMMENT ON COLUMN log_login.actor_name               IS '操作人姓名快照';
COMMENT ON COLUMN log_login.source                   IS '来源：WEB / API / JOB / SYSTEM / DATABASE';
COMMENT ON COLUMN log_login.client_ip                IS '来源 IP';
COMMENT ON COLUMN log_login.client_region            IS 'IP 归属地';
COMMENT ON COLUMN log_login.session_id               IS '登录会话 ID，关联 sys_login_session.id';
COMMENT ON COLUMN log_login.user_id                  IS '事件主体用户 ID';
COMMENT ON COLUMN log_login.account                  IS '账号快照';
COMMENT ON COLUMN log_login.action                   IS '动作：LOGIN / REFRESH / SWITCH_TENANT / LOGOUT / REVOKE / EXPIRE / TOKEN_REUSE / IMPERSONATE_START / IMPERSONATE_END';
COMMENT ON COLUMN log_login.result                   IS '结果：SUCCESS 成功 / REJECTED 拒绝 / FAILURE 失败';
COMMENT ON COLUMN log_login.error_code               IS '错误码';
COMMENT ON COLUMN log_login.user_agent               IS 'User-Agent，最长 4 KiB';
COMMENT ON COLUMN log_login.login_device             IS '登录端类型：WEB 浏览器 / MOBILE_APP 移动端 / MINI_PROGRAM 小程序 / PDA_APP PDA';
COMMENT ON COLUMN log_login.impersonation_session_id IS '代入会话 ID';
COMMENT ON COLUMN log_login.context                  IS '登录上下文 JSON，包含会话有效期、租户切换及服务实例信息';

-- 首次安装的数据变更捕获函数
CREATE FUNCTION log_data_change_diff(p_old jsonb, p_new jsonb, p_masked text[])
    RETURNS TABLE
            (
                changed_fields text[],
                changes        jsonb
            )
    LANGUAGE sql
    IMMUTABLE
AS
$$
WITH pairs AS (SELECT COALESCE(o.key, n.key) AS field,
                      o.value                AS before_value,
                      n.value                AS after_value
               FROM jsonb_each(COALESCE(p_old, '{}'::jsonb)) o
                        FULL OUTER JOIN jsonb_each(COALESCE(p_new, '{}'::jsonb)) n ON o.key = n.key
               WHERE COALESCE(o.key, n.key) NOT IN
                     ('id', 'created_at', 'created_by', 'created_by_name',
                      'updated_at', 'updated_by', 'updated_by_name', 'version', 'deleted')
                 AND o.value IS DISTINCT FROM n.value)
SELECT COALESCE(array_agg(field ORDER BY field), '{}'::text[]),
       COALESCE(jsonb_agg(
                        CASE
                            WHEN field = ANY (COALESCE(p_masked, '{}'::text[])) THEN
                                jsonb_build_object(
                                        'field', field,
                                        'value_type', jsonb_typeof(COALESCE(after_value, before_value)),
                                        'before_present', p_old IS NOT NULL,
                                        'after_present', p_new IS NOT NULL,
                                        'masked', true)
                            ELSE
                                jsonb_build_object(
                                        'field', field,
                                        'value_type', jsonb_typeof(COALESCE(after_value, before_value)),
                                        'before', before_value,
                                        'after', after_value,
                                        'before_present', p_old IS NOT NULL,
                                        'after_present', p_new IS NOT NULL,
                                        'masked', false)
                            END
                        ORDER BY field), '[]'::jsonb)
FROM pairs;
$$;

COMMENT ON FUNCTION log_data_change_diff(jsonb, jsonb, text[]) IS
    '计算行快照差异，供数据变更触发器写 log_data_change 使用；排除主键与审计列，保留 tenant_id 以便记录租户迁移前后';

CREATE FUNCTION log_data_change_capture() RETURNS trigger
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = public, pg_temp
AS
$$
DECLARE
    -- TG_ARGV[0] 忽略列，TG_ARGV[1] 遮罩列，TG_ARGV[2] 主键列名缺省 id；审计列已由 diff 函数排除
    v_ignored    text[] := CASE WHEN TG_NARGS >= 1 AND btrim(TG_ARGV[0]) <> ''
                                THEN string_to_array(replace(TG_ARGV[0], ' ', ''), ',')
                                ELSE '{}'::text[] END;
    v_masked     text[] := CASE WHEN TG_NARGS >= 2 AND btrim(TG_ARGV[1]) <> ''
                                THEN string_to_array(replace(TG_ARGV[1], ' ', ''), ',')
                                ELSE '{}'::text[] END;
    v_pk_column  text   := CASE WHEN TG_NARGS >= 3 AND btrim(TG_ARGV[2]) <> ''
                                THEN btrim(TG_ARGV[2])
                                ELSE 'id' END;
    v_ctx        jsonb;
    v_old        jsonb;
    v_new        jsonb;
    v_kind       text := TG_OP;
    v_fields     text[];
    v_changes    jsonb;
    v_tenant_id  bigint;
    v_now        timestamptz := clock_timestamp();
    v_row_id     text;
    v_client_ip  inet;
BEGIN
    -- 1. 读取应用执行信息，并从新旧记录中移除忽略列
    v_ctx := nullif(current_setting('app.log_context', true), '')::jsonb;

    v_old := CASE WHEN TG_OP = 'INSERT' THEN NULL ELSE to_jsonb(OLD) - v_ignored END;
    v_new := CASE WHEN TG_OP = 'DELETE' THEN NULL ELSE to_jsonb(NEW) - v_ignored END;

    -- 设置值按敏感级别遮罩，新旧记录任一侧敏感时都隐藏前后值
    IF TG_TABLE_NAME = 'sys_setting_definition' THEN
        IF EXISTS (SELECT 1
                   FROM (VALUES (v_old), (v_new)) AS snapshots(row_data)
                   WHERE row_data IS NOT NULL
                     AND COALESCE((row_data ->> 'sensitive_level')::integer, 1) <> 0) THEN
            v_masked := array_append(v_masked, 'default_value');
        END IF;
    ELSIF TG_TABLE_NAME = 'sys_setting_value' THEN
        -- 定义缺失或已删除时保留遮罩，普通设置才记录前后值
        IF EXISTS (SELECT 1
                   FROM (VALUES (v_old), (v_new)) AS snapshots(row_data)
                            LEFT JOIN sys_setting_definition AS definition
                                ON definition.setting_key = row_data ->> 'setting_key'
                                   AND definition.deleted = 0
                   WHERE row_data IS NOT NULL
                     AND COALESCE(definition.sensitive_level, 1) <> 0) THEN
            v_masked := array_append(v_masked, 'setting_value');
        END IF;
    END IF;

    -- 2. 将逻辑删除和恢复转换为删除和新增记录，避免差异计算忽略 deleted 后漏记变更
    -- NULL 与 '0' 同义（未删除）；非空且非 '0' 才算删除，避免 NULL <> '0' 落入恢复分支
    IF TG_OP = 'UPDATE' AND (to_jsonb(OLD) ->> 'deleted') IS DISTINCT FROM (to_jsonb(NEW) ->> 'deleted') THEN
        IF COALESCE(to_jsonb(NEW) ->> 'deleted', '0') <> '0' THEN
            -- 逻辑删除：按删除记录，保留完整的删除前快照
            v_kind := 'DELETE';
            v_new := NULL;
        ELSE
            -- 恢复：按新增记录，保留恢复后的完整快照
            v_kind := 'INSERT';
            v_old := NULL;
        END IF;
    END IF;

    -- 3. 比较剩余字段并对敏感值脱敏，没有字段变化时跳过记录
    SELECT d.changed_fields, d.changes INTO v_fields, v_changes
    FROM log_data_change_diff(v_old, v_new, v_masked) d;

    IF v_fields IS NULL OR cardinality(v_fields) = 0 THEN
        RETURN NULL;
    END IF;

    -- 4. 获取租户、主键和客户端 IP，没有应用执行信息时租户 ID 为空
    v_tenant_id := (v_ctx ->> 'tenantId')::bigint;

    -- 主键列可由 TG_ARGV[2] 指定，取不到时使用占位符，满足 row_id 非空约束
    v_row_id := COALESCE(NULLIF(btrim(COALESCE(v_new, v_old) ->> v_pk_column), ''), '-');

    -- 非法 IP 不抛错，避免把可预期的转换失败变成业务故障
    IF v_ctx IS NOT NULL
        AND COALESCE(btrim(v_ctx ->> 'clientIp'), '') <> ''
        AND pg_input_is_valid(v_ctx ->> 'clientIp', 'inet') THEN
        v_client_ip := (v_ctx ->> 'clientIp')::inet;
    ELSE
        v_client_ip := NULL;
    END IF;

    -- 5. 写入变更日志，没有应用执行信息时来源记为 DATABASE
    INSERT INTO log_data_change (id, occurred_at, recorded_at, trace_id, tenant_id,
                                 actor_id, actor_name, source, client_ip, client_region,
                                 table_name, row_id, change_kind, changed_fields, changes, context)
    VALUES (uuidv7(),
            COALESCE((v_ctx ->> 'occurredAt')::timestamptz, v_now),
            v_now,
            v_ctx ->> 'traceId',
            v_tenant_id,
            (v_ctx ->> 'actorId')::bigint,
            v_ctx ->> 'actorName',
            COALESCE(v_ctx ->> 'source', 'DATABASE'),
            v_client_ip,
            v_ctx ->> 'clientRegion',
            TG_TABLE_NAME,
            v_row_id,
            v_kind,
            v_fields,
            v_changes,
            -- SECURITY DEFINER 函数内的 current_user 是函数所有者，不是连接的登录角色
            -- session_user 才是会话登录身份；application_name 只是客户端连接名，不是可信用户身份
            -- 数据库生成的键覆盖应用传入的同名键；历史行没有 dbSessionUser 仍可查询
            COALESCE(v_ctx -> 'context', '{}'::jsonb)
                || jsonb_build_object('dbUser', current_user,
                                      'dbSessionUser', session_user,
                                      'dbApplication', current_setting('application_name', true)));
    RETURN NULL;
END;
$$;

COMMENT ON FUNCTION log_data_change_capture() IS '行级 AFTER 触发器：读 app.log_context，写 log_data_change；采集失败回滚业务事务';

CREATE TRIGGER trg_sys_user_change AFTER INSERT OR UPDATE OR DELETE ON sys_user
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture('last_login_ip,last_login_time,preferences');

CREATE TRIGGER trg_sys_role_change AFTER INSERT OR UPDATE OR DELETE ON sys_role
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_tenant_plan_change AFTER INSERT OR UPDATE OR DELETE ON sys_tenant_plan
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_tenant_change AFTER INSERT OR UPDATE OR DELETE ON sys_tenant
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

-- 记录组织、授权及配置变更，当前工作上下文不参与成员变更记录
CREATE TRIGGER trg_sys_identity_change AFTER INSERT OR UPDATE OR DELETE ON sys_identity
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture('', 'credential');

CREATE TRIGGER trg_sys_org_change AFTER INSERT OR UPDATE OR DELETE ON sys_org
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_dept_change AFTER INSERT OR UPDATE OR DELETE ON sys_dept
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_position_change AFTER INSERT OR UPDATE OR DELETE ON sys_position
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_menu_change AFTER INSERT OR UPDATE OR DELETE ON sys_menu
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_user_org_change AFTER INSERT OR UPDATE OR DELETE ON sys_user_org
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_user_dept_change AFTER INSERT OR UPDATE OR DELETE ON sys_user_dept
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_user_position_change AFTER INSERT OR UPDATE OR DELETE ON sys_user_position
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_user_role_change AFTER INSERT OR UPDATE OR DELETE ON sys_user_role
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_role_menu_change AFTER INSERT OR UPDATE OR DELETE ON sys_role_menu
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_role_data_rule_change AFTER INSERT OR UPDATE OR DELETE ON sys_role_data_rule
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_role_field_rule_change AFTER INSERT OR UPDATE OR DELETE ON sys_role_field_rule
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_position_role_change AFTER INSERT OR UPDATE OR DELETE ON sys_position_role
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_dept_position_change AFTER INSERT OR UPDATE OR DELETE ON sys_dept_position
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_dict_change AFTER INSERT OR UPDATE OR DELETE ON sys_dict
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_dict_item_change AFTER INSERT OR UPDATE OR DELETE ON sys_dict_item
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_tenant_user_change AFTER INSERT OR UPDATE OR DELETE ON sys_tenant_user
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture('current_org_id,current_dept_id,current_position_id');

-- 邀请发出与处理属于需要追溯的授权变更，记录字段前后值
CREATE TRIGGER trg_sys_tenant_invitation_change AFTER INSERT OR UPDATE OR DELETE ON sys_tenant_invitation
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_tenant_menu_change AFTER INSERT OR UPDATE OR DELETE ON sys_tenant_menu
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_setting_definition_change AFTER INSERT OR UPDATE OR DELETE ON sys_setting_definition
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_setting_value_change AFTER INSERT OR UPDATE OR DELETE ON sys_setting_value
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

CREATE TRIGGER trg_sys_table_filter_field_change AFTER INSERT OR UPDATE OR DELETE ON sys_table_filter_field
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

-- ============================================================
-- 十、文件服务
-- 文件记录按租户隔离；存储配置由平台统一维护，默认本地存储见 V1.0.0_2
-- ============================================================

-- ------------------------------------------------------------
-- sys_file
-- 业务模块、类型、记录ID和单号均可为空；未关联业务的文件不会被自动清理
-- 附件类型 category 只表示用途，文件归属仍看 business_module / business_type / business_id
-- ------------------------------------------------------------
CREATE TABLE sys_file
(
    id              BIGINT       NOT NULL,
    original_name   VARCHAR(255) NOT NULL,
    extension       VARCHAR(16)  NOT NULL DEFAULT '',
    mime_type       VARCHAR(128) NOT NULL,
    file_type       VARCHAR(24)  NOT NULL,
    size_bytes      BIGINT       NOT NULL,
    storage_code    VARCHAR(64)  NOT NULL,
    object_key      VARCHAR(512) NOT NULL,
    business_module VARCHAR(32),
    business_type   VARCHAR(64),
    business_id     BIGINT,
    business_no     VARCHAR(128),
    category        VARCHAR(32),
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_file_pkey PRIMARY KEY (id),
    CONSTRAINT uk_sys_file_storage_object UNIQUE (storage_code, object_key),
    CONSTRAINT ck_sys_file_size_bytes CHECK (size_bytes >= 0),
    CONSTRAINT ck_sys_file_deleted CHECK (deleted IN (0, 1))
);
CREATE INDEX idx_sys_file_tenant_created
    ON sys_file (tenant_id, created_at DESC, id DESC)
    WHERE deleted = 0;
CREATE INDEX idx_sys_file_platform_created
    ON sys_file (created_at DESC, id DESC)
    WHERE deleted = 0 AND tenant_id IS NULL;
CREATE INDEX idx_sys_file_business
    ON sys_file (tenant_id, business_type, business_id)
    WHERE deleted = 0;
CREATE INDEX idx_sys_file_module
    ON sys_file (tenant_id, business_module, created_at DESC)
    WHERE deleted = 0;
CREATE INDEX idx_sys_file_deleted
    ON sys_file (id)
    WHERE deleted = 1;
COMMENT ON TABLE  sys_file                 IS '系统文件表，保存上传成功的文件信息';
COMMENT ON COLUMN sys_file.id              IS '主键ID';
COMMENT ON COLUMN sys_file.original_name   IS '原始文件名';
COMMENT ON COLUMN sys_file.extension       IS '文件扩展名，小写，不含点号';
COMMENT ON COLUMN sys_file.mime_type       IS '文件内容类型（MIME），由服务端校验后写入';
COMMENT ON COLUMN sys_file.file_type       IS '文件分类：image-图片 document-文档 video-视频 audio-音频 archive-压缩包 other-其他';
COMMENT ON COLUMN sys_file.size_bytes      IS '文件大小，单位字节';
COMMENT ON COLUMN sys_file.storage_code    IS '存储编码，关联 sys_file_storage.code';
COMMENT ON COLUMN sys_file.object_key      IS '文件在存储中的相对路径，已包含配置的前缀，读写时不再拼接';
COMMENT ON COLUMN sys_file.business_module IS '所属业务模块，可为空';
COMMENT ON COLUMN sys_file.business_type   IS '所属业务类型，可为空';
COMMENT ON COLUMN sys_file.business_id     IS '关联的业务记录ID，可为空';
COMMENT ON COLUMN sys_file.business_no     IS '关联的业务单号，用于展示和搜索，可为空';
COMMENT ON COLUMN sys_file.category        IS '附件类型，保存业务声明的枚举名，如 CONTRACT；业务没有声明附件类型时为空';
COMMENT ON COLUMN sys_file.tenant_id       IS '租户ID；平台文件为 NULL';
COMMENT ON COLUMN sys_file.created_at      IS '创建时间';
COMMENT ON COLUMN sys_file.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_file.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_file.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_file.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_file.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_file.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_file.deleted         IS '逻辑删除：0-未删除 1-已删除；删除后由清理任务移除实际文件';

-- ------------------------------------------------------------
-- sys_file_storage
-- 存储驱动由插件提供；普通配置与密钥分开保存，密钥逐项加密
-- ------------------------------------------------------------
CREATE TABLE sys_file_storage
(
    id              BIGINT       NOT NULL,
    code            VARCHAR(64)  NOT NULL,
    name            VARCHAR(64)  NOT NULL,
    provider        VARCHAR(32)  NOT NULL,
    config          TEXT         NOT NULL DEFAULT '{}',
    secret_config   TEXT,
    is_default      SMALLINT     NOT NULL DEFAULT 0,
    status          SMALLINT     NOT NULL DEFAULT 1,
    remark          VARCHAR(256),
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_file_storage_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_file_storage_is_default CHECK (is_default IN (0, 1)),
    CONSTRAINT ck_sys_file_storage_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_file_storage_default_enabled CHECK (is_default = 0 OR status = 1),
    CONSTRAINT ck_sys_file_storage_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_file_storage_code
    ON sys_file_storage (code)
    WHERE deleted = 0;
CREATE UNIQUE INDEX uk_sys_file_storage_default
    ON sys_file_storage (is_default)
    WHERE deleted = 0 AND is_default = 1;
COMMENT ON TABLE  sys_file_storage                 IS '文件存储配置表，由平台统一维护，各租户共用';
COMMENT ON COLUMN sys_file_storage.id              IS '主键ID';
COMMENT ON COLUMN sys_file_storage.code            IS '存储编码，供文件记录和租户配置引用；创建后不可修改';
COMMENT ON COLUMN sys_file_storage.name            IS '显示名称';
COMMENT ON COLUMN sys_file_storage.provider        IS '存储驱动标识，如 local、s3；创建后不可修改';
COMMENT ON COLUMN sys_file_storage.config          IS '普通配置 JSON，不含密钥';
COMMENT ON COLUMN sys_file_storage.secret_config   IS '密钥配置 JSON；键名明文，值逐项使用 AES-GCM 加密';
COMMENT ON COLUMN sys_file_storage.is_default      IS '是否平台默认存储：0-否 1-是；最多一个，且必须为启用状态';
COMMENT ON COLUMN sys_file_storage.status          IS '状态：0-停用 1-启用；停用后不再接收新上传，已有文件仍可读取';
COMMENT ON COLUMN sys_file_storage.remark          IS '备注';
COMMENT ON COLUMN sys_file_storage.created_at      IS '创建时间';
COMMENT ON COLUMN sys_file_storage.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_file_storage.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_file_storage.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_file_storage.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_file_storage.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_file_storage.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_file_storage.deleted         IS '逻辑删除：0-未删除 1-已删除';

CREATE TRIGGER trg_sys_file_storage_change AFTER INSERT OR UPDATE OR DELETE ON sys_file_storage
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture('', 'secret_config');

-- ------------------------------------------------------------
-- sys_file_template
-- 导入模板按用途配置文件限制，可附样例文件，单据模板和数据模板则按编码、语言和格式分条保存
-- 平台模板为默认值，租户同编码模板整组覆盖平台模板；仓储按工作区显式限定，不经过租户拦截器
-- 开启数据变更记录，记录谁替换了模板文件
-- ------------------------------------------------------------
CREATE TABLE sys_file_template
(
    id              BIGINT         NOT NULL,
    business_module VARCHAR(32)    NOT NULL,
    business_type   VARCHAR(64)    NOT NULL,
    template_type   VARCHAR(16)    NOT NULL DEFAULT 'IMPORT',
    code            VARCHAR(64)    NOT NULL,
    locale          VARCHAR(16)    NOT NULL DEFAULT 'zh-CN',
    name            VARCHAR(128)   NOT NULL,
    description     VARCHAR(255),
    file_format     VARCHAR(8),
    file_id         BIGINT,
    config          JSONB,
    archive_file    SMALLINT       NOT NULL DEFAULT 0,
    sort            INTEGER        NOT NULL DEFAULT 0,
    status          SMALLINT       NOT NULL DEFAULT 1,
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER        NOT NULL DEFAULT 0,
    deleted         SMALLINT       NOT NULL DEFAULT 0,
    CONSTRAINT sys_file_template_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_file_template_type CHECK (template_type IN ('IMPORT', 'DOCUMENT', 'DATASET')),
    CONSTRAINT ck_sys_file_template_archive_file CHECK (archive_file IN (0, 1)),
    CONSTRAINT ck_sys_file_template_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_file_template_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT ck_sys_file_template_content CHECK (
        (template_type = 'IMPORT' AND file_format IS NULL AND config IS NOT NULL)
        OR (template_type = 'DOCUMENT' AND file_format IN ('XLSX', 'DOCX') AND file_id IS NOT NULL AND config IS NOT NULL)
        OR (template_type = 'DOCUMENT' AND file_format IN ('HTML', 'PDF') AND file_id IS NULL AND config IS NOT NULL)
        OR (template_type = 'DATASET' AND file_format IN ('XLSX', 'CSV') AND file_id IS NOT NULL AND config IS NOT NULL))
);
-- 同一工作区、业务和模板类型下，编码、语言和格式的组合唯一，NULLS NOT DISTINCT 使平台的空租户 ID 和导入模板的空格式也参与判重
CREATE UNIQUE INDEX uk_sys_file_template_code
    ON sys_file_template (tenant_id, business_module, business_type, template_type, code, locale, file_format) NULLS NOT DISTINCT
    WHERE deleted = 0;

COMMENT ON TABLE  sys_file_template                 IS '文件模板表，分导入模板、单据模板和数据模板；平台模板为默认值，租户同编码模板整组覆盖平台模板';
COMMENT ON COLUMN sys_file_template.id              IS '主键ID';
COMMENT ON COLUMN sys_file_template.business_module IS '适用的业务模块，取值同 file_business_source 字典';
COMMENT ON COLUMN sys_file_template.business_type   IS '适用的业务类型，取值同 file_business_source 字典';
COMMENT ON COLUMN sys_file_template.template_type   IS '模板类型：IMPORT-导入模板 DOCUMENT-单据模板 DATASET-数据模板';
COMMENT ON COLUMN sys_file_template.code            IS '模板编码，同一工作区、同一业务、同一模板类型内标识一个模板，创建后不可修改；单据模板和数据模板同一编码按语言与格式分条存储';
COMMENT ON COLUMN sys_file_template.locale          IS '语言版本（如 zh-CN、en-US）；导入模板固定 zh-CN';
COMMENT ON COLUMN sys_file_template.name            IS '模板名称，原文或 i18n 键';
COMMENT ON COLUMN sys_file_template.description    IS '模板用途，原文或 i18n 键';
COMMENT ON COLUMN sys_file_template.file_format     IS '导出格式：单据模板支持 HTML、XLSX、DOCX、PDF，数据模板支持 XLSX、CSV，导入模板为空';
COMMENT ON COLUMN sys_file_template.file_id         IS '模板文件ID，关联 sys_file.id，文件归属 system:template:模板ID；无样例导入模板及单据模板的 HTML、PDF 为空';
COMMENT ON COLUMN sys_file_template.config          IS '按模板类型存放的配置：导入模板含用途与文件行数规则，单据模板含 HTML 内容、页面设置、PDF 源格式与自定义字段，数据模板含列配置、时间字段与最大跨度天数';
COMMENT ON COLUMN sys_file_template.archive_file    IS '存档文件：0-否 1-是；开启后单据导出成品存进所属单据附件并写带任务ID的日志';
COMMENT ON COLUMN sys_file_template.sort            IS '下拉顺序，升序';
COMMENT ON COLUMN sys_file_template.status          IS '状态：0-停用 1-启用；停用后不出现在导入导出的选择中';
COMMENT ON COLUMN sys_file_template.tenant_id       IS '租户ID；平台模板为 NULL';
COMMENT ON COLUMN sys_file_template.created_at      IS '创建时间';
COMMENT ON COLUMN sys_file_template.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_file_template.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_file_template.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_file_template.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_file_template.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_file_template.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_file_template.deleted         IS '逻辑删除：0-未删除 1-已删除';

CREATE TRIGGER trg_sys_file_template_change AFTER INSERT OR UPDATE OR DELETE ON sys_file_template
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

-- ============================================================
-- 十一、后台任务
-- 用户发起、在后台进行的附件上传和打包下载等工作记在 sys_task，右上角任务入口按它显示进度和结果
-- 心跳和计数更新频繁，不绑定数据变更触发器，需要长期留痕的动作另写操作日志；内置清理任务 panovaTaskCleanup 见 V1.0.0_2
-- ============================================================

-- ------------------------------------------------------------
-- sys_task
-- ------------------------------------------------------------
CREATE TABLE sys_task
(
    id              BIGINT         NOT NULL,
    type            VARCHAR(64)    NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    business_module VARCHAR(32),
    business_type   VARCHAR(64),
    business_id     BIGINT,
    business_no     VARCHAR(128),
    total           INTEGER        NOT NULL DEFAULT 0,
    succeeded       INTEGER        NOT NULL DEFAULT 0,
    failed          INTEGER        NOT NULL DEFAULT 0,
    payload         JSONB          NOT NULL DEFAULT '{}'::jsonb,
    result          JSONB          NOT NULL DEFAULT '{}'::jsonb,
    result_file_id  BIGINT,
    error_code      VARCHAR(128),
    expires_at      TIMESTAMPTZ(6),
    started_at      TIMESTAMPTZ(6),
    heartbeat_at    TIMESTAMPTZ(6),
    finished_at     TIMESTAMPTZ(6),
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER        NOT NULL DEFAULT 0,
    deleted         SMALLINT       NOT NULL DEFAULT 0,
    CONSTRAINT sys_task_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_task_status
        CHECK (status IN ('PENDING', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT ck_sys_task_counts CHECK (total >= 0 AND succeeded >= 0 AND failed >= 0),
    CONSTRAINT ck_sys_task_payload CHECK (jsonb_typeof(payload) = 'object'),
    CONSTRAINT ck_sys_task_result CHECK (jsonb_typeof(result) = 'object'),
    CONSTRAINT ck_sys_task_deleted CHECK (deleted IN (0, 1))
);
-- 任务入口查当前用户在当前工作区未清除的任务
CREATE INDEX idx_sys_task_owner
    ON sys_task (tenant_id, created_by, created_at DESC)
    WHERE deleted = 0;
-- 清理任务查找中断的任务
CREATE INDEX idx_sys_task_active
    ON sys_task (status)
    WHERE status IN ('PENDING', 'RUNNING');
-- 清理任务查找到期的任务
CREATE INDEX idx_sys_task_expires
    ON sys_task (expires_at)
    WHERE expires_at IS NOT NULL;

COMMENT ON TABLE  sys_task                 IS '后台任务表，记录用户发起的上传、打包下载等工作的过程与结果，结束 30 天后由清理任务删除';
COMMENT ON COLUMN sys_task.id              IS '主键ID';
COMMENT ON COLUMN sys_task.type            IS '任务类型，格式为 模块:编码，如 system:file-upload；由业务模块声明，不加约束';
COMMENT ON COLUMN sys_task.status          IS '状态：PENDING-等待 RUNNING-进行中 SUCCEEDED-成功 FAILED-失败（含部分失败） CANCELLED-已取消 EXPIRED-结果已过期';
COMMENT ON COLUMN sys_task.business_module IS '关联单据的业务模块，可为空';
COMMENT ON COLUMN sys_task.business_type   IS '关联单据的业务类型，可为空';
COMMENT ON COLUMN sys_task.business_id     IS '关联单据的记录ID，可为空';
COMMENT ON COLUMN sys_task.business_no     IS '关联单据的单号，用于任务标题，可为空';
COMMENT ON COLUMN sys_task.total           IS '处理对象总数';
COMMENT ON COLUMN sys_task.succeeded       IS '成功数';
COMMENT ON COLUMN sys_task.failed          IS '失败数';
COMMENT ON COLUMN sys_task.payload         IS '任务输入（JSON 对象），结构按 type 区分：上传任务为待登记的对象，打包任务为已校验的文件ID';
COMMENT ON COLUMN sys_task.result          IS '结构化结果（JSON 对象），如逐个文件的结果';
COMMENT ON COLUMN sys_task.result_file_id  IS '结果文件ID，关联 sys_file.id，如打包生成的 zip';
COMMENT ON COLUMN sys_task.error_code      IS '整体失败原因的 i18n 键，如 task.interrupted';
COMMENT ON COLUMN sys_task.expires_at      IS '到期时间，到期后由清理任务处理：上传任务删除未登记的对象，打包任务删除结果文件';
COMMENT ON COLUMN sys_task.started_at      IS '开始时间';
COMMENT ON COLUMN sys_task.heartbeat_at    IS '最近心跳时间，进行中超过 5 分钟没有心跳判为中断';
COMMENT ON COLUMN sys_task.finished_at     IS '结束时间';
COMMENT ON COLUMN sys_task.tenant_id       IS '租户ID；平台任务为 NULL';
COMMENT ON COLUMN sys_task.created_at      IS '创建时间';
COMMENT ON COLUMN sys_task.created_by      IS '创建人ID，即任务发起人';
COMMENT ON COLUMN sys_task.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_task.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_task.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_task.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_task.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_task.deleted         IS '逻辑删除：0-未删除 1-用户已在任务面板清除';

-- ============================================================
-- 十二、编码规则
-- 规则配置记录数据变更，计数和已发编号高频写入，不绑定数据变更触发器
-- 平台规则随版本发布，见 V1.0.0_2
-- ============================================================

-- ------------------------------------------------------------
-- sys_code_rule
-- tenant_id 为 NULL 是平台规则；租户规则只覆盖格式，名称、长度和变量沿用平台规则
-- ------------------------------------------------------------
CREATE TABLE sys_code_rule
(
    id                  BIGINT       NOT NULL,
    rule_code           VARCHAR(64)  NOT NULL,
    rule_name           VARCHAR(128),
    max_length          INTEGER,
    variables           JSONB,
    segments            JSONB        NOT NULL,
    reset_cycle         VARCHAR(16)  NOT NULL DEFAULT 'NONE',
    sequence_dimensions JSONB        NOT NULL DEFAULT '[]',
    date_source         VARCHAR(16)  NOT NULL DEFAULT 'CURRENT_DATE',
    overflow_policy     VARCHAR(16)  NOT NULL DEFAULT 'EXPAND',
    status              SMALLINT     NOT NULL DEFAULT 1,
    tenant_id           BIGINT,
    created_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by          BIGINT,
    created_by_name     VARCHAR(64),
    updated_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by          BIGINT,
    updated_by_name     VARCHAR(64),
    version             INTEGER      NOT NULL DEFAULT 0,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_code_rule_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_code_rule_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_code_rule_reset_cycle CHECK (reset_cycle IN ('NONE', 'DAY', 'WEEK', 'MONTH', 'YEAR')),
    CONSTRAINT ck_sys_code_rule_date_source CHECK (date_source IN ('CURRENT_DATE', 'BUSINESS_DATE')),
    CONSTRAINT ck_sys_code_rule_overflow_policy CHECK (overflow_policy IN ('EXPAND', 'REJECT')),
    CONSTRAINT ck_sys_code_rule_max_length CHECK (max_length IS NULL OR max_length BETWEEN 1 AND 255),
    CONSTRAINT ck_sys_code_rule_variables CHECK (variables IS NULL OR jsonb_typeof(variables) = 'array'),
    CONSTRAINT ck_sys_code_rule_segments CHECK (jsonb_typeof(segments) = 'array'),
    CONSTRAINT ck_sys_code_rule_dimensions CHECK (jsonb_typeof(sequence_dimensions) = 'array'),
    CONSTRAINT ck_sys_code_rule_scope_fields CHECK (
        (tenant_id IS NULL AND rule_name IS NOT NULL AND max_length IS NOT NULL AND variables IS NOT NULL)
        OR (tenant_id IS NOT NULL AND rule_name IS NULL AND max_length IS NULL AND variables IS NULL)),
    CONSTRAINT ck_sys_code_rule_deleted CHECK (deleted IN (0, 1))
);
-- 同一工作区内规则编码唯一，NULLS NOT DISTINCT 使平台规则也参与判断
CREATE UNIQUE INDEX uk_sys_code_rule_code
    ON sys_code_rule (tenant_id, rule_code) NULLS NOT DISTINCT
    WHERE deleted = 0;
COMMENT ON TABLE  sys_code_rule                     IS '编码规则表；平台规则为默认规则，租户规则可覆盖格式';
COMMENT ON COLUMN sys_code_rule.id                  IS '主键ID';
COMMENT ON COLUMN sys_code_rule.rule_code           IS '规则编码，如 sales.order；同一工作区内唯一';
COMMENT ON COLUMN sys_code_rule.rule_name           IS '规则名称，原文或 i18n 键；仅平台规则填写';
COMMENT ON COLUMN sys_code_rule.max_length          IS '编号最大长度；仅平台规则填写';
COMMENT ON COLUMN sys_code_rule.variables           IS '业务变量声明（JSON 数组，每项含 code、name）；仅平台规则填写';
COMMENT ON COLUMN sys_code_rule.segments            IS '段列表（JSON 数组），按顺序拼成编号；type 取值 TEXT、DATE、SEQUENCE、VARIABLE、MAPPING';
COMMENT ON COLUMN sys_code_rule.reset_cycle         IS '流水重置周期：NONE-不重置 DAY-按日 WEEK-按 ISO 周 MONTH-按月 YEAR-按年';
COMMENT ON COLUMN sys_code_rule.sequence_dimensions IS '独立计数维度（JSON 数组，元素为变量编码）；为空时共用一个流水';
COMMENT ON COLUMN sys_code_rule.date_source         IS '日期来源：CURRENT_DATE-当前日期 BUSINESS_DATE-业务日期；业务日期为空时取当前日期';
COMMENT ON COLUMN sys_code_rule.overflow_policy     IS '流水号超出位数时的处理：EXPAND-扩位 REJECT-拒绝取号';
COMMENT ON COLUMN sys_code_rule.status              IS '状态：0-停用 1-启用；租户规则停用后改用平台规则，平台规则停用后取号报错';
COMMENT ON COLUMN sys_code_rule.tenant_id           IS '租户ID；平台规则为 NULL';
COMMENT ON COLUMN sys_code_rule.created_at          IS '创建时间';
COMMENT ON COLUMN sys_code_rule.created_by          IS '创建人ID';
COMMENT ON COLUMN sys_code_rule.created_by_name     IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_code_rule.updated_at          IS '最后更新时间';
COMMENT ON COLUMN sys_code_rule.updated_by          IS '最后更新人ID';
COMMENT ON COLUMN sys_code_rule.updated_by_name     IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_code_rule.version             IS '乐观锁版本号';
COMMENT ON COLUMN sys_code_rule.deleted             IS '逻辑删除：0-未删除 1-已删除';

CREATE TRIGGER trg_sys_code_rule_change AFTER INSERT OR UPDATE OR DELETE ON sys_code_rule
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

-- ------------------------------------------------------------
-- sys_code_sequence
-- 每个计数键一行，不使用逻辑删除和乐观锁
-- ------------------------------------------------------------
CREATE TABLE sys_code_sequence
(
    id            BIGINT       NOT NULL,
    rule_code     VARCHAR(64)  NOT NULL,
    period_value  VARCHAR(16)  NOT NULL DEFAULT '',
    dim_key       VARCHAR(512) NOT NULL DEFAULT '',
    current_value BIGINT       NOT NULL,
    tenant_id     BIGINT,
    created_at    TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    CONSTRAINT sys_code_sequence_pkey PRIMARY KEY (id),
    CONSTRAINT uk_sys_code_sequence_key UNIQUE NULLS NOT DISTINCT (tenant_id, rule_code, period_value, dim_key),
    CONSTRAINT ck_sys_code_sequence_current_value CHECK (current_value >= 0)
);
COMMENT ON TABLE  sys_code_sequence               IS '编码计数表；计数键由工作区、规则编码、周期值和维度键组成';
COMMENT ON COLUMN sys_code_sequence.id            IS '主键ID';
COMMENT ON COLUMN sys_code_sequence.rule_code     IS '规则编码，如 sales.order';
COMMENT ON COLUMN sys_code_sequence.period_value  IS '周期值，如 2026W41；不重置时为空字符串';
COMMENT ON COLUMN sys_code_sequence.dim_key       IS '维度键：按变量编码排序写成“编码=值”，多个以分号连接，如 orgCode=SH；无维度时为空字符串';
COMMENT ON COLUMN sys_code_sequence.current_value IS '已发出的最大流水值';
COMMENT ON COLUMN sys_code_sequence.tenant_id     IS '租户ID；平台计数为 NULL';
COMMENT ON COLUMN sys_code_sequence.created_at    IS '创建时间';
COMMENT ON COLUMN sys_code_sequence.updated_at    IS '最后一次取号或设置的时间';

-- ------------------------------------------------------------
-- sys_code_issued
-- 只插入不更新；不做分区，因为分区键必须包含在唯一键中，按时间分区会让唯一约束只在单个分区内生效
-- ------------------------------------------------------------
CREATE TABLE sys_code_issued
(
    id         BIGINT       NOT NULL,
    rule_code  VARCHAR(64)  NOT NULL,
    code_value VARCHAR(255) NOT NULL,
    tenant_id  BIGINT,
    issued_at  TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    CONSTRAINT sys_code_issued_pkey PRIMARY KEY (id),
    CONSTRAINT uk_sys_code_issued_code UNIQUE NULLS NOT DISTINCT (tenant_id, rule_code, code_value)
);
-- 编码规则管理页按规则查看已发编号，最近发出的在前；平台编号的租户列为空，同样走该索引
CREATE INDEX idx_sys_code_issued_recent ON sys_code_issued (tenant_id, rule_code, issued_at DESC, id DESC);
COMMENT ON TABLE  sys_code_issued            IS '已发编号表，保证同一工作区、同一规则不会发出重复编号';
COMMENT ON COLUMN sys_code_issued.id         IS '主键ID';
COMMENT ON COLUMN sys_code_issued.rule_code  IS '规则编码，如 sales.order';
COMMENT ON COLUMN sys_code_issued.code_value IS '已发出的编号';
COMMENT ON COLUMN sys_code_issued.tenant_id  IS '租户ID；平台编号为 NULL';
COMMENT ON COLUMN sys_code_issued.issued_at  IS '发出时间';

-- ============================================================
-- 十三、消息中心
-- 渠道账号、场景配置、消息模板、公告、消息、投递六张表
-- 场景定义只存在于代码中，表内保存运行配置；渠道、场景、模板和公告记录数据变更，消息与投递明细不重复记录
-- ============================================================

-- ------------------------------------------------------------
-- sys_message_channel
-- 结构参照 sys_file_storage，渠道账号只属于平台
-- ------------------------------------------------------------
CREATE TABLE sys_message_channel
(
    id              BIGINT       NOT NULL,
    code            VARCHAR(64)  NOT NULL,
    name            VARCHAR(100) NOT NULL,
    channel_type    VARCHAR(16)  NOT NULL,
    provider        VARCHAR(32)  NOT NULL,
    config          JSONB        NOT NULL DEFAULT '{}',
    secret_config   JSONB        NOT NULL DEFAULT '{}',
    is_default      SMALLINT     NOT NULL DEFAULT 0,
    rate_limit      INTEGER,
    status          SMALLINT     NOT NULL DEFAULT 1,
    remark          VARCHAR(500),
    tenant_id       BIGINT,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER      NOT NULL DEFAULT 0,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_message_channel_pkey PRIMARY KEY (id),
    -- 编码被投递记录引用，删除后也不复用，因此唯一约束不带逻辑删除条件
    CONSTRAINT uk_sys_message_channel_code UNIQUE (code),
    CONSTRAINT ck_sys_message_channel_type CHECK (channel_type IN ('EMAIL', 'SMS', 'WECOM', 'FEISHU', 'DINGTALK')),
    CONSTRAINT ck_sys_message_channel_config CHECK (jsonb_typeof(config) = 'object'),
    CONSTRAINT ck_sys_message_channel_secret_config CHECK (jsonb_typeof(secret_config) = 'object'),
    CONSTRAINT ck_sys_message_channel_is_default CHECK (is_default IN (0, 1)),
    CONSTRAINT ck_sys_message_channel_rate_limit CHECK (rate_limit IS NULL OR rate_limit > 0),
    CONSTRAINT ck_sys_message_channel_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_message_channel_default_enabled CHECK (is_default = 0 OR status = 1),
    CONSTRAINT ck_sys_message_channel_platform CHECK (tenant_id IS NULL),
    CONSTRAINT ck_sys_message_channel_deleted CHECK (deleted IN (0, 1))
);
-- 每种渠道类型最多一个默认账号
CREATE UNIQUE INDEX uk_sys_message_channel_default
    ON sys_message_channel (channel_type)
    WHERE is_default = 1 AND deleted = 0;
COMMENT ON TABLE  sys_message_channel                 IS '消息渠道账号表，只由平台维护；场景配置、模板和投递通过账号编码引用';
COMMENT ON COLUMN sys_message_channel.id              IS '主键ID';
COMMENT ON COLUMN sys_message_channel.code            IS '账号编码，创建后不可修改，删除后也不复用';
COMMENT ON COLUMN sys_message_channel.name            IS '显示名称';
COMMENT ON COLUMN sys_message_channel.channel_type    IS '渠道类型：EMAIL-邮件 SMS-短信 WECOM-企业微信 FEISHU-飞书 DINGTALK-钉钉';
COMMENT ON COLUMN sys_message_channel.provider        IS '驱动标识，如 smtp、aliyun-sms、wecom、feishu、dingtalk；创建后不可修改';
COMMENT ON COLUMN sys_message_channel.config          IS '普通配置（JSON 对象），如服务器地址、端口、发件人、签名';
COMMENT ON COLUMN sys_message_channel.secret_config   IS '密钥配置（JSON 对象）；键名明文，值逐项使用 AES-GCM 加密，接口只返回已填写的键名';
COMMENT ON COLUMN sys_message_channel.is_default      IS '是否该渠道类型的默认账号：0-否 1-是；每种类型最多一个，且必须为启用状态';
COMMENT ON COLUMN sys_message_channel.rate_limit      IS '每分钟发送上限；为空表示不限制';
COMMENT ON COLUMN sys_message_channel.status          IS '状态：0-停用 1-启用；停用后不再发送新消息，等待重试的投递记为失败';
COMMENT ON COLUMN sys_message_channel.remark          IS '备注';
COMMENT ON COLUMN sys_message_channel.tenant_id       IS '租户ID；渠道账号只属于平台，固定为 NULL';
COMMENT ON COLUMN sys_message_channel.created_at      IS '创建时间';
COMMENT ON COLUMN sys_message_channel.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_message_channel.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_message_channel.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_message_channel.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_message_channel.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_message_channel.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_message_channel.deleted         IS '逻辑删除：0-未删除 1-已删除';

CREATE TRIGGER trg_sys_message_channel_change AFTER INSERT OR UPDATE OR DELETE ON sys_message_channel
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture('', 'secret_config');

-- ------------------------------------------------------------
-- sys_message_scene
-- 每个工作区每个场景最多一行，只保存改过的场景
-- 没有记录时平台使用代码默认值；租户的渠道与开关继承平台，接收人规则使用代码默认值
-- ------------------------------------------------------------
CREATE TABLE sys_message_scene
(
    id                    BIGINT       NOT NULL,
    scene_code            VARCHAR(64)  NOT NULL,
    name                  VARCHAR(100) NOT NULL,
    channels              JSONB        NOT NULL DEFAULT '[]',
    receiver_rules        JSONB        NOT NULL DEFAULT '[]',
    template_codes        JSONB,
    default_template_code VARCHAR(64),
    retry_policy          JSONB,
    status                SMALLINT     NOT NULL DEFAULT 1,
    remark                VARCHAR(500),
    tenant_id             BIGINT,
    created_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by            BIGINT,
    created_by_name       VARCHAR(64),
    updated_at            TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by            BIGINT,
    updated_by_name       VARCHAR(64),
    version               INTEGER      NOT NULL DEFAULT 0,
    deleted               SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_message_scene_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_message_scene_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_message_scene_channels CHECK (jsonb_typeof(channels) = 'array'),
    CONSTRAINT ck_sys_message_scene_receiver_rules CHECK (jsonb_typeof(receiver_rules) = 'array'),
    CONSTRAINT ck_sys_message_scene_template_codes
        CHECK (template_codes IS NULL OR jsonb_typeof(template_codes) = 'array'),
    CONSTRAINT ck_sys_message_scene_default_template
        CHECK (default_template_code IS NULL
            OR (template_codes IS NOT NULL AND template_codes @> jsonb_build_array(default_template_code))),
    CONSTRAINT ck_sys_message_scene_retry_policy CHECK (retry_policy IS NULL OR jsonb_typeof(retry_policy) = 'object'),
    CONSTRAINT ck_sys_message_scene_deleted CHECK (deleted IN (0, 1))
);
-- 同一工作区内场景编码唯一；恢复默认逻辑删除本行，之后可再次保存，因此只约束未删除记录
CREATE UNIQUE INDEX uk_sys_message_scene_code
    ON sys_message_scene (tenant_id, scene_code) NULLS NOT DISTINCT
    WHERE deleted = 0;
COMMENT ON TABLE  sys_message_scene                       IS '消息场景配置表，保存开关、名称、渠道和接收人规则；平台行限定向租户开放的渠道，租户行在此范围内选择';
COMMENT ON COLUMN sys_message_scene.id                    IS '主键ID';
COMMENT ON COLUMN sys_message_scene.scene_code            IS '场景编码，对应代码中的场景定义，如 sales.order.approved';
COMMENT ON COLUMN sys_message_scene.name                  IS '显示名称，原文或 i18n 键；初始值为代码中的场景名称键';
COMMENT ON COLUMN sys_message_scene.channels              IS '渠道（JSON 数组，每项含 channel 和可选的 channelCode）；平台行为向租户开放的渠道及默认账号，租户行为本租户的选择，不能超出平台范围；SMS 必须绑定账号';
COMMENT ON COLUMN sys_message_scene.receiver_rules        IS '接收人规则（JSON 数组，每项含 mode、type 及类型参数）；固定外部地址只保存密文和脱敏值；手动发送和公告有各自的范围，此处为空数组';
COMMENT ON COLUMN sys_message_scene.template_codes        IS '关联的模板编码（JSON 数组）；为空表示未设置，租户沿用平台的关联，平台只有预置模板可用';
COMMENT ON COLUMN sys_message_scene.default_template_code IS '默认模板编码，必须在 template_codes 中；为空表示使用场景的预置模板';
COMMENT ON COLUMN sys_message_scene.retry_policy          IS '重试策略 JSON，预留字段，保存时原样保留；目前发送使用系统固定的重试次数和间隔';
COMMENT ON COLUMN sys_message_scene.status                IS '状态：0-停用 1-启用；平台停用时租户不能启用，SECURITY 分类不能停用';
COMMENT ON COLUMN sys_message_scene.remark                IS '备注';
COMMENT ON COLUMN sys_message_scene.tenant_id             IS '租户ID；平台配置为 NULL';
COMMENT ON COLUMN sys_message_scene.created_at            IS '创建时间';
COMMENT ON COLUMN sys_message_scene.created_by            IS '创建人ID';
COMMENT ON COLUMN sys_message_scene.created_by_name       IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_message_scene.updated_at            IS '最后更新时间';
COMMENT ON COLUMN sys_message_scene.updated_by            IS '最后更新人ID';
COMMENT ON COLUMN sys_message_scene.updated_by_name       IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_message_scene.version               IS '乐观锁版本号';
COMMENT ON COLUMN sys_message_scene.deleted               IS '逻辑删除：0-未删除 1-已删除；恢复默认时删除本行';

CREATE TRIGGER trg_sys_message_scene_change AFTER INSERT OR UPDATE OR DELETE ON sys_message_scene
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

-- ------------------------------------------------------------
-- sys_message_template
-- 一行是一份有编码的模板，由场景配置按编码关联；不使用逻辑删除，删除时按版本物理删除
-- 各场景的预置模板见 V1.0.0_2，可以修改，不能删除
-- ------------------------------------------------------------
CREATE TABLE sys_message_template
(
    id               BIGINT       NOT NULL,
    code             VARCHAR(64)  NOT NULL,
    name             VARCHAR(100) NOT NULL,
    locales          JSONB        NOT NULL,
    default_locale   VARCHAR(16)  NOT NULL,
    contents         JSONB        NOT NULL,
    sms_channel_code VARCHAR(64),
    remark           VARCHAR(500),
    tenant_id        BIGINT,
    created_at       TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by       BIGINT,
    created_by_name  VARCHAR(64),
    updated_at       TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by       BIGINT,
    updated_by_name  VARCHAR(64),
    version          INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT sys_message_template_pkey PRIMARY KEY (id),
    CONSTRAINT uk_sys_message_template_code UNIQUE NULLS NOT DISTINCT (tenant_id, code),
    CONSTRAINT uk_sys_message_template_name UNIQUE NULLS NOT DISTINCT (tenant_id, name),
    CONSTRAINT ck_sys_message_template_locales CHECK (jsonb_typeof(locales) = 'array' AND jsonb_array_length(locales) > 0),
    CONSTRAINT ck_sys_message_template_default_locale CHECK (locales @> jsonb_build_array(default_locale)),
    CONSTRAINT ck_sys_message_template_contents CHECK (jsonb_typeof(contents) = 'object')
);
COMMENT ON TABLE  sys_message_template                  IS '消息模板表，一行是一份有编码的模板，不属于某个场景，由场景配置按编码关联；场景定义引用的编码对应平台的预置模板';
COMMENT ON COLUMN sys_message_template.id               IS '主键ID';
COMMENT ON COLUMN sys_message_template.code             IS '模板编码，创建后不能修改；同一工作区内唯一，租户编码不能与平台编码重复';
COMMENT ON COLUMN sys_message_template.name             IS '模板名称，同一工作区内唯一；预置模板为 i18n 键，显示时翻译';
COMMENT ON COLUMN sys_message_template.locales          IS '已选语言（JSON 数组），如 ["zh-CN", "en-US"]';
COMMENT ON COLUMN sys_message_template.default_locale   IS '默认语言，必须在 locales 中；接收人的语言不在已选语言内时使用';
COMMENT ON COLUMN sys_message_template.contents         IS '各渠道各语言的内容（JSON 对象，渠道 → 语言 → 内容）；站内信和邮件正文为清洗后的 HTML，短信含预览文案、服务商模板编号、签名和参数映射';
COMMENT ON COLUMN sys_message_template.sms_channel_code IS '短信模板编号、签名和参数映射所属的渠道账号编码；配置了正式短信内容时必填，且须与场景使用的账号一致';
COMMENT ON COLUMN sys_message_template.remark           IS '备注';
COMMENT ON COLUMN sys_message_template.tenant_id        IS '租户ID；平台模板为 NULL，租户可以关联但不能修改';
COMMENT ON COLUMN sys_message_template.created_at       IS '创建时间';
COMMENT ON COLUMN sys_message_template.created_by       IS '创建人ID';
COMMENT ON COLUMN sys_message_template.created_by_name  IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_message_template.updated_at       IS '最后更新时间';
COMMENT ON COLUMN sys_message_template.updated_by       IS '最后更新人ID';
COMMENT ON COLUMN sys_message_template.updated_by_name  IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_message_template.version          IS '乐观锁版本号；删除时的物理删除同样校验版本';

CREATE TRIGGER trg_sys_message_template_change AFTER INSERT OR UPDATE OR DELETE ON sys_message_template
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();

-- ------------------------------------------------------------
-- sys_announcement
-- 正文只存本表；锁定接收人的名单和个人阅读状态存在 sys_message_delivery
-- ------------------------------------------------------------
CREATE TABLE sys_announcement
(
    id                  BIGINT       NOT NULL,
    announcement_no     VARCHAR(64),
    title               VARCHAR(200) NOT NULL,
    summary             VARCHAR(500),
    section_code        VARCHAR(64),
    urgency             VARCHAR(16)  NOT NULL DEFAULT 'NORMAL',
    publish_dept_id     BIGINT,
    publish_dept_name   VARCHAR(100),
    content             TEXT         NOT NULL,
    attachment_file_ids JSONB        NOT NULL DEFAULT '[]',
    receiver_scope      JSONB        NOT NULL DEFAULT '[]',
    lock_receiver_flag  SMALLINT     NOT NULL DEFAULT 0,
    target_tenant_mode  VARCHAR(16),
    target_tenant_ids   JSONB,
    target_member_type  VARCHAR(16),
    read_requirement    VARCHAR(16)  NOT NULL DEFAULT 'NONE',
    receipt_deadline    TIMESTAMPTZ(6),
    display_modes       JSONB        NOT NULL DEFAULT '["BOARD"]',
    top_flag            SMALLINT     NOT NULL DEFAULT 0,
    top_until           TIMESTAMPTZ(6),
    notify_channels     JSONB        NOT NULL DEFAULT '["IN_APP"]',
    scheduled_at        TIMESTAMPTZ(6),
    publish_error       VARCHAR(1000),
    expire_at           TIMESTAMPTZ(6),
    status              VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    published_at        TIMESTAMPTZ(6),
    withdrawn_at        TIMESTAMPTZ(6),
    withdraw_reason     VARCHAR(500),
    message_id          BIGINT,
    tenant_id           BIGINT,
    created_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by          BIGINT,
    created_by_name     VARCHAR(64),
    updated_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by          BIGINT,
    updated_by_name     VARCHAR(64),
    version             INTEGER      NOT NULL DEFAULT 0,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_announcement_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_announcement_urgency CHECK (urgency IN ('NORMAL', 'IMPORTANT', 'URGENT')),
    CONSTRAINT ck_sys_announcement_attachments CHECK (jsonb_typeof(attachment_file_ids) = 'array'),
    CONSTRAINT ck_sys_announcement_receiver_scope CHECK (jsonb_typeof(receiver_scope) = 'array'),
    CONSTRAINT ck_sys_announcement_lock_receiver CHECK (lock_receiver_flag IN (0, 1)),
    CONSTRAINT ck_sys_announcement_target_tenant_mode CHECK (target_tenant_mode IS NULL OR target_tenant_mode IN ('ALL', 'SPECIFIED')),
    CONSTRAINT ck_sys_announcement_target_tenant_ids CHECK (target_tenant_ids IS NULL OR jsonb_typeof(target_tenant_ids) = 'array'),
    CONSTRAINT ck_sys_announcement_target_specified CHECK (target_tenant_mode IS DISTINCT FROM 'SPECIFIED'
        OR (jsonb_typeof(target_tenant_ids) = 'array' AND jsonb_array_length(target_tenant_ids) > 0)),
    CONSTRAINT ck_sys_announcement_target_member_type CHECK (target_member_type IS NULL OR target_member_type IN ('ALL_MEMBERS', 'TENANT_ADMINS')),
    -- 投放租户和面向人员只属于平台公告
    CONSTRAINT ck_sys_announcement_target_platform CHECK (tenant_id IS NULL
        OR (target_tenant_mode IS NULL AND target_tenant_ids IS NULL AND target_member_type IS NULL)),
    CONSTRAINT ck_sys_announcement_read_requirement CHECK (read_requirement IN ('NONE', 'REQUIRED', 'RECEIPT')),
    -- 统一回执截止只用于必读并回执的锁定公告，须晚于发布时间，且不晚于过期时间
    CONSTRAINT ck_sys_announcement_receipt_deadline CHECK (receipt_deadline IS NULL
        OR (read_requirement = 'RECEIPT' AND lock_receiver_flag = 1
        AND (expire_at IS NULL OR receipt_deadline <= expire_at)
        AND (scheduled_at IS NULL OR scheduled_at < receipt_deadline)
        AND (published_at IS NULL OR published_at < receipt_deadline))),
    CONSTRAINT ck_sys_announcement_display_modes CHECK (jsonb_typeof(display_modes) = 'array'),
    CONSTRAINT ck_sys_announcement_top_flag CHECK (top_flag IN (0, 1)),
    CONSTRAINT ck_sys_announcement_top_until CHECK (top_until IS NULL OR top_flag = 1),
    CONSTRAINT ck_sys_announcement_notify_channels CHECK (jsonb_typeof(notify_channels) = 'array'),
    CONSTRAINT ck_sys_announcement_expire_after_publish CHECK (expire_at IS NULL
        OR ((published_at IS NULL OR expire_at > published_at) AND (scheduled_at IS NULL OR expire_at > scheduled_at))),
    CONSTRAINT ck_sys_announcement_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'EXPIRED', 'WITHDRAWN')),
    CONSTRAINT ck_sys_announcement_published CHECK (status <> 'PUBLISHED'
        OR (published_at IS NOT NULL AND announcement_no IS NOT NULL AND message_id IS NOT NULL)),
    CONSTRAINT ck_sys_announcement_scheduled CHECK (status <> 'SCHEDULED' OR scheduled_at IS NOT NULL),
    CONSTRAINT ck_sys_announcement_withdrawn CHECK (status <> 'WITHDRAWN' OR (withdrawn_at IS NOT NULL AND withdraw_reason IS NOT NULL)),
    CONSTRAINT ck_sys_announcement_deleted CHECK (deleted IN (0, 1))
);
-- 公告编号同一工作区唯一，撤回和删除后也不复用
CREATE UNIQUE INDEX uk_sys_announcement_no
    ON sys_announcement (tenant_id, announcement_no) NULLS NOT DISTINCT
    WHERE announcement_no IS NOT NULL;
CREATE INDEX idx_sys_announcement_scheduled
    ON sys_announcement (scheduled_at, id)
    WHERE status = 'SCHEDULED' AND publish_error IS NULL AND deleted = 0;
CREATE INDEX idx_sys_announcement_status_expire ON sys_announcement (status, expire_at)                   WHERE deleted = 0;
CREATE INDEX idx_sys_announcement_list          ON sys_announcement (status, top_flag, published_at DESC) WHERE deleted = 0;
COMMENT ON TABLE  sys_announcement                     IS '公告表；普通公告按当前范围判断可见性，锁定接收人的公告另存发布时的接收名单';
COMMENT ON COLUMN sys_announcement.id                  IS '主键ID';
COMMENT ON COLUMN sys_announcement.announcement_no     IS '公告编号，发布时按编码规则 system.announcement 生成；同一工作区内唯一，草稿为空，撤回后保留';
COMMENT ON COLUMN sys_announcement.title               IS '标题';
COMMENT ON COLUMN sys_announcement.summary             IS '摘要';
COMMENT ON COLUMN sys_announcement.section_code        IS '栏目，取字典 announcement_section，只用于筛选和展示';
COMMENT ON COLUMN sys_announcement.urgency             IS '紧急程度：NORMAL-普通 IMPORTANT-重要 URGENT-紧急';
COMMENT ON COLUMN sys_announcement.publish_dept_id     IS '发布部门ID，关联 sys_dept.id；手工填写发布部门时为空';
COMMENT ON COLUMN sys_announcement.publish_dept_name   IS '发布部门名称，显示在落款处';
COMMENT ON COLUMN sys_announcement.content             IS '正文 HTML，已清洗';
COMMENT ON COLUMN sys_announcement.attachment_file_ids IS '附件文件ID（JSON 数组），关联 sys_file.id';
COMMENT ON COLUMN sys_announcement.receiver_scope      IS '发布范围（JSON 数组），结构同接收人规则，只允许 ALL、USER、ROLE、POSITION、DEPT、ORG';
COMMENT ON COLUMN sys_announcement.lock_receiver_flag  IS '是否锁定接收人：0-否 1-是；锁定后发布时保存用户名单，查看时仍须在当前可见范围内';
COMMENT ON COLUMN sys_announcement.target_tenant_mode  IS '投放租户：ALL-全部租户 SPECIFIED-指定租户；仅平台公告';
COMMENT ON COLUMN sys_announcement.target_tenant_ids   IS '指定投放的租户ID（JSON 数组）；仅平台公告';
COMMENT ON COLUMN sys_announcement.target_member_type  IS '面向人员：ALL_MEMBERS-全部成员 TENANT_ADMINS-仅租户管理员；仅平台公告';
COMMENT ON COLUMN sys_announcement.read_requirement    IS '阅读要求：NONE-无 REQUIRED-必读 RECEIPT-必读并回执';
COMMENT ON COLUMN sys_announcement.receipt_deadline    IS '统一回执截止时间；仅锁定接收人且必读并回执时可填';
COMMENT ON COLUMN sys_announcement.display_modes       IS '展示方式（JSON 数组）：BOARD-公告栏 POPUP-弹窗 BANNER-顶部横幅';
COMMENT ON COLUMN sys_announcement.top_flag            IS '是否置顶：0-否 1-是';
COMMENT ON COLUMN sys_announcement.top_until           IS '置顶截止时间，到期后自动取消置顶';
COMMENT ON COLUMN sys_announcement.notify_channels     IS '发布提醒渠道（JSON 数组），只能选择平台和当前工作区已开放的渠道';
COMMENT ON COLUMN sys_announcement.scheduled_at        IS '定时发布时间；立即发布时为空';
COMMENT ON COLUMN sys_announcement.publish_error       IS '定时发布遇到的配置问题；有值时暂停自动发布，管理员保存或重新发布后清空';
COMMENT ON COLUMN sys_announcement.expire_at           IS '过期时间；为空表示长期有效';
COMMENT ON COLUMN sys_announcement.status              IS '状态：DRAFT-草稿 SCHEDULED-待发布 PUBLISHED-已发布 EXPIRED-已过期 WITHDRAWN-已撤回';
COMMENT ON COLUMN sys_announcement.published_at        IS '实际发布时间';
COMMENT ON COLUMN sys_announcement.withdrawn_at        IS '撤回时间';
COMMENT ON COLUMN sys_announcement.withdraw_reason     IS '撤回原因';
COMMENT ON COLUMN sys_announcement.message_id          IS '发布时生成的消息ID，关联 sys_message.id';
COMMENT ON COLUMN sys_announcement.tenant_id           IS '租户ID；平台公告为 NULL';
COMMENT ON COLUMN sys_announcement.created_at          IS '创建时间';
COMMENT ON COLUMN sys_announcement.created_by          IS '创建人ID';
COMMENT ON COLUMN sys_announcement.created_by_name     IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_announcement.updated_at          IS '最后更新时间';
COMMENT ON COLUMN sys_announcement.updated_by          IS '最后更新人ID';
COMMENT ON COLUMN sys_announcement.updated_by_name     IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_announcement.version             IS '乐观锁版本号';
COMMENT ON COLUMN sys_announcement.deleted             IS '逻辑删除：0-未删除 1-已删除';

CREATE TRIGGER trg_sys_announcement_change AFTER INSERT OR UPDATE OR DELETE ON sys_announcement
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture('publish_error');

-- ------------------------------------------------------------
-- sys_message
-- 接收人在准备阶段解析并写入投递记录，之后不再重新解析
-- ------------------------------------------------------------
CREATE TABLE sys_message
(
    id                      BIGINT       NOT NULL,
    source_type             VARCHAR(16)  NOT NULL,
    source_id               BIGINT,
    scene_code              VARCHAR(64)  NOT NULL,
    template_code           VARCHAR(64),
    category                VARCHAR(16)  NOT NULL,
    priority                VARCHAR(16)  NOT NULL DEFAULT 'NORMAL',
    biz_key                 VARCHAR(192) NOT NULL,
    title                   VARCHAR(500),
    variables               JSONB        NOT NULL DEFAULT '{}',
    related                 JSONB        NOT NULL DEFAULT '{}',
    contacts                JSONB        NOT NULL DEFAULT '{}',
    extra_receivers         JSONB        NOT NULL DEFAULT '{}',
    receiver_rules_override JSONB,
    requested_channels      JSONB,
    manual_content          JSONB,
    anchor_org_id           BIGINT,
    anchor_dept_id          BIGINT,
    action                  JSONB,
    attachment_file_ids     JSONB        NOT NULL DEFAULT '[]',
    operator_id             BIGINT,
    send_at                 TIMESTAMPTZ(6) NOT NULL,
    sent_at                 TIMESTAMPTZ(6),
    status                  VARCHAR(16)  NOT NULL,
    receiver_count          INTEGER      NOT NULL DEFAULT 0,
    success_count           INTEGER      NOT NULL DEFAULT 0,
    failed_count            INTEGER      NOT NULL DEFAULT 0,
    last_error              VARCHAR(1000),
    tenant_id               BIGINT,
    created_at              TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by              BIGINT,
    created_by_name         VARCHAR(64),
    updated_at              TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by              BIGINT,
    updated_by_name         VARCHAR(64),
    version                 INTEGER      NOT NULL DEFAULT 0,
    deleted                 SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT sys_message_pkey PRIMARY KEY (id),
    -- 幂等键不带逻辑删除条件，删除后的业务事件也不会再次发送
    CONSTRAINT uk_sys_message_biz_key UNIQUE NULLS NOT DISTINCT (tenant_id, scene_code, biz_key),
    CONSTRAINT ck_sys_message_source_type CHECK (source_type IN ('BUSINESS', 'MANUAL', 'ANNOUNCEMENT', 'TEST')),
    CONSTRAINT ck_sys_message_category CHECK (category IN ('BUSINESS', 'SYSTEM', 'SECURITY', 'MARKETING')),
    CONSTRAINT ck_sys_message_priority CHECK (priority IN ('NORMAL', 'IMPORTANT', 'URGENT')),
    CONSTRAINT ck_sys_message_variables CHECK (jsonb_typeof(variables) = 'object'),
    CONSTRAINT ck_sys_message_related CHECK (jsonb_typeof(related) = 'object'),
    CONSTRAINT ck_sys_message_contacts CHECK (jsonb_typeof(contacts) = 'object'),
    CONSTRAINT ck_sys_message_extra_receivers CHECK (jsonb_typeof(extra_receivers) = 'object'),
    CONSTRAINT ck_sys_message_rules_override CHECK (receiver_rules_override IS NULL OR jsonb_typeof(receiver_rules_override) = 'array'),
    CONSTRAINT ck_sys_message_requested_channels CHECK (requested_channels IS NULL OR jsonb_typeof(requested_channels) = 'array'),
    CONSTRAINT ck_sys_message_manual_content CHECK (manual_content IS NULL OR jsonb_typeof(manual_content) = 'object'),
    -- 手动发送必须保存本次范围、渠道选择和正文
    CONSTRAINT ck_sys_message_manual CHECK (source_type <> 'MANUAL'
        OR (receiver_rules_override IS NOT NULL AND requested_channels IS NOT NULL AND manual_content IS NOT NULL)),
    CONSTRAINT ck_sys_message_announcement_source CHECK (source_type <> 'ANNOUNCEMENT' OR source_id IS NOT NULL),
    CONSTRAINT ck_sys_message_action CHECK (action IS NULL OR jsonb_typeof(action) = 'object'),
    CONSTRAINT ck_sys_message_attachments CHECK (jsonb_typeof(attachment_file_ids) = 'array'),
    CONSTRAINT ck_sys_message_status CHECK (status IN ('SCHEDULED', 'PENDING', 'PREPARING', 'PROCESSING', 'COMPLETED',
        'PARTIAL_FAILED', 'FAILED', 'CANCELED')),
    CONSTRAINT ck_sys_message_counts CHECK (receiver_count >= 0 AND success_count >= 0 AND failed_count >= 0),
    CONSTRAINT ck_sys_message_deleted CHECK (deleted IN (0, 1))
);
CREATE INDEX idx_sys_message_status_send_at ON sys_message (status, send_at, id) WHERE deleted = 0;
CREATE INDEX idx_sys_message_tenant_created ON sys_message(tenant_id, created_at DESC, id DESC) WHERE deleted = 0;
COMMENT ON TABLE  sys_message                         IS '消息表；一次业务事件、一次手动发送或一次公告发布对应一行';
COMMENT ON COLUMN sys_message.id                      IS '主键ID';
COMMENT ON COLUMN sys_message.source_type             IS '来源类型：BUSINESS-业务事件 MANUAL-手动发送 ANNOUNCEMENT-公告发布 TEST-测试发送';
COMMENT ON COLUMN sys_message.source_id               IS '来源ID；公告发布和公告提醒时为公告ID，由服务端写入';
COMMENT ON COLUMN sys_message.scene_code              IS '场景编码';
COMMENT ON COLUMN sys_message.template_code           IS '发送方指定的模板编码；为空，或已不在场景的可用模板中时，使用场景的默认模板';
COMMENT ON COLUMN sys_message.category                IS '消息分类：BUSINESS-业务 SYSTEM-系统 SECURITY-安全 MARKETING-营销；冗余存储，便于筛选';
COMMENT ON COLUMN sys_message.priority                IS '优先级：NORMAL-普通 IMPORTANT-重要 URGENT-紧急';
COMMENT ON COLUMN sys_message.biz_key                 IS '幂等键，同一工作区同一场景内唯一；重复提交时返回原消息';
COMMENT ON COLUMN sys_message.title                   IS '消息标题，创建或准备投递时写入，用于发送记录列表展示';
COMMENT ON COLUMN sys_message.variables               IS '业务变量（JSON 对象）；不得包含登录密码、访问令牌';
COMMENT ON COLUMN sys_message.related                 IS '人员基准对应的用户ID（JSON 对象），如 {"creator": 123}';
COMMENT ON COLUMN sys_message.contacts                IS '外部联系人（JSON 对象，联系人编码 → 姓名和地址），地址加密保存';
COMMENT ON COLUMN sys_message.extra_receivers         IS '业务代码额外指定的内部用户和外部地址（JSON 对象），外部地址加密保存';
COMMENT ON COLUMN sys_message.receiver_rules_override IS '手动发送本次选择的范围（JSON 数组），结构同接收人规则，外部地址加密；到点按此范围解析，不修改场景配置';
COMMENT ON COLUMN sys_message.requested_channels      IS '本次选择的渠道（JSON 数组）；手动发送必填，业务消息未传时不额外限制';
COMMENT ON COLUMN sys_message.manual_content          IS '手动消息内容（JSON 对象）：标题、清洗后的 HTML、纯文本摘要，以及可选的短信账号、审核模板、签名和参数';
COMMENT ON COLUMN sys_message.anchor_org_id           IS '组织基准：单据所属组织ID';
COMMENT ON COLUMN sys_message.anchor_dept_id          IS '组织基准：单据所属部门ID';
COMMENT ON COLUMN sys_message.action                  IS '站内信跳转路由和参数（JSON 对象）';
COMMENT ON COLUMN sys_message.attachment_file_ids     IS '邮件附件文件ID（JSON 数组）；重试时沿用原文件ID';
COMMENT ON COLUMN sys_message.operator_id             IS '操作人ID；系统定时触发、无人操作时为空';
COMMENT ON COLUMN sys_message.send_at                 IS '计划发送时间；立即发送时等于创建时间';
COMMENT ON COLUMN sys_message.sent_at                 IS '实际发送时间：公告站内发布取发布时间，其他消息取最后一次成功投递的时间';
COMMENT ON COLUMN sys_message.status                  IS '状态：SCHEDULED-等待定时 PENDING-待准备 PREPARING-准备中 PROCESSING-发送中 COMPLETED-已完成 PARTIAL_FAILED-部分失败 FAILED-失败 CANCELED-已取消；PREPARING 超过 5 分钟未更新视为中断，可重新领取';
COMMENT ON COLUMN sys_message.receiver_count          IS '接收人数；不含公告的站内名单和阅读记录';
COMMENT ON COLUMN sys_message.success_count           IS '投递成功数';
COMMENT ON COLUMN sys_message.failed_count            IS '投递失败数';
COMMENT ON COLUMN sys_message.last_error              IS '错误摘要，已脱敏';
COMMENT ON COLUMN sys_message.tenant_id               IS '租户ID；平台消息为 NULL';
COMMENT ON COLUMN sys_message.created_at              IS '创建时间';
COMMENT ON COLUMN sys_message.created_by              IS '创建人ID';
COMMENT ON COLUMN sys_message.created_by_name         IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_message.updated_at              IS '最后更新时间';
COMMENT ON COLUMN sys_message.updated_by              IS '最后更新人ID';
COMMENT ON COLUMN sys_message.updated_by_name         IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_message.version                 IS '乐观锁版本号';
COMMENT ON COLUMN sys_message.deleted                 IS '逻辑删除：0-未删除 1-已删除';

-- ------------------------------------------------------------
-- sys_message_delivery
-- 发送状态通过 FOR UPDATE SKIP LOCKED 领取，并按原状态条件更新推进；不使用逻辑删除和乐观锁
-- ------------------------------------------------------------
CREATE TABLE sys_message_delivery
(
    id                  BIGINT       NOT NULL,
    message_id          BIGINT       NOT NULL,
    source_type         VARCHAR(16)  NOT NULL,
    channel             VARCHAR(16)  NOT NULL,
    receiver_type       VARCHAR(16)  NOT NULL,
    user_id             BIGINT,
    receiver_name       VARCHAR(100),
    receiver_key        VARCHAR(192) NOT NULL,
    address_cipher      TEXT,
    address_mask        VARCHAR(128),
    locale              VARCHAR(16),
    title               VARCHAR(500),
    content             TEXT,
    summary             VARCHAR(500),
    channel_code        VARCHAR(64),
    payload_snapshot    JSONB,
    status              VARCHAR(16)  NOT NULL,
    attempt_count       INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at     TIMESTAMPTZ(6),
    provider_message_id VARCHAR(256),
    sent_at             TIMESTAMPTZ(6),
    last_error          VARCHAR(1000),
    read_at             TIMESTAMPTZ(6),
    receipt_at          TIMESTAMPTZ(6),
    tenant_id           BIGINT,
    created_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    CONSTRAINT sys_message_delivery_pkey PRIMARY KEY (id),
    CONSTRAINT uk_sys_message_delivery_receiver UNIQUE (message_id, channel, receiver_key),
    CONSTRAINT ck_sys_message_delivery_source_type CHECK (source_type IN ('BUSINESS', 'MANUAL', 'ANNOUNCEMENT', 'TEST')),
    CONSTRAINT ck_sys_message_delivery_channel CHECK (channel IN ('IN_APP', 'EMAIL', 'SMS', 'WECOM', 'FEISHU', 'DINGTALK')),
    CONSTRAINT ck_sys_message_delivery_receiver_type CHECK (receiver_type IN ('USER', 'EXTERNAL')),
    -- 内部用户必须有用户 ID；外部地址没有用户 ID，必须有地址密文
    CONSTRAINT ck_sys_message_delivery_receiver CHECK ((receiver_type = 'USER' AND user_id IS NOT NULL)
        OR (receiver_type = 'EXTERNAL' AND user_id IS NULL AND address_cipher IS NOT NULL)),
    -- 站内信只发给内部用户，不需要地址
    CONSTRAINT ck_sys_message_delivery_in_app CHECK (channel <> 'IN_APP'
        OR (receiver_type = 'USER' AND address_cipher IS NULL)),
    CONSTRAINT ck_sys_message_delivery_payload_snapshot CHECK (payload_snapshot IS NULL OR jsonb_typeof(payload_snapshot) = 'object'),
    CONSTRAINT ck_sys_message_delivery_status CHECK (status IN ('PENDING', 'SENDING', 'SUCCEEDED', 'FAILED', 'CANCELED',
        'SKIPPED')),
    CONSTRAINT ck_sys_message_delivery_attempt_count CHECK (attempt_count >= 0),
    -- 已读和回执只属于站内行，回执仅用于公告
    CONSTRAINT ck_sys_message_delivery_read_state CHECK (channel = 'IN_APP'
        OR (read_at IS NULL AND receipt_at IS NULL)),
    CONSTRAINT ck_sys_message_delivery_receipt CHECK (receipt_at IS NULL OR source_type = 'ANNOUNCEMENT')
);
CREATE INDEX idx_sys_message_delivery_pending
    ON sys_message_delivery (next_attempt_at, id)
    WHERE status = 'PENDING';
CREATE INDEX idx_sys_message_delivery_sending
    ON sys_message_delivery (updated_at, id)
    WHERE status = 'SENDING';
CREATE INDEX idx_sys_message_delivery_user ON sys_message_delivery (user_id, source_type, created_at DESC);
CREATE INDEX idx_sys_message_delivery_unread
    ON sys_message_delivery (user_id)
    WHERE channel = 'IN_APP' AND status = 'SUCCEEDED' AND read_at IS NULL;
CREATE INDEX idx_sys_message_delivery_message_status ON sys_message_delivery (message_id, status);
CREATE INDEX idx_sys_message_delivery_expiry
    ON sys_message_delivery (created_at, id)
    WHERE source_type IN ('BUSINESS', 'MANUAL');
COMMENT ON TABLE  sys_message_delivery                     IS '消息投递表；每个接收人在每个渠道上一行，公告的站内行同时记录锁定名单、个人阅读和回执状态';
COMMENT ON COLUMN sys_message_delivery.id                  IS '主键ID';
COMMENT ON COLUMN sys_message_delivery.message_id          IS '消息ID，关联 sys_message.id';
COMMENT ON COLUMN sys_message_delivery.source_type         IS '来源类型，冗余自所属消息，用于查询和清理';
COMMENT ON COLUMN sys_message_delivery.channel             IS '渠道：IN_APP-站内信 EMAIL-邮件 SMS-短信 WECOM-企业微信 FEISHU-飞书 DINGTALK-钉钉';
COMMENT ON COLUMN sys_message_delivery.receiver_type       IS '接收人类型：USER-内部用户 EXTERNAL-外部地址';
COMMENT ON COLUMN sys_message_delivery.user_id             IS '内部用户ID，关联 sys_user.id；接收人类型为 USER 时必填';
COMMENT ON COLUMN sys_message_delivery.receiver_name       IS '接收人名称';
COMMENT ON COLUMN sys_message_delivery.receiver_key        IS '去重键：内部用户为 user:<ID>，外部地址为规范化地址的摘要；公告站内行固定为 user:<ID>';
COMMENT ON COLUMN sys_message_delivery.address_cipher      IS '接收地址密文；站内信为空';
COMMENT ON COLUMN sys_message_delivery.address_mask        IS '接收地址脱敏值，用于展示';
COMMENT ON COLUMN sys_message_delivery.locale              IS '渲染使用的语言';
COMMENT ON COLUMN sys_message_delivery.title               IS '渲染后的标题或邮件主题；公告站内行为空';
COMMENT ON COLUMN sys_message_delivery.content             IS '渲染后的正文：站内信和邮件为清洗后的 HTML，短信为纯文本预览；公告站内行为空';
COMMENT ON COLUMN sys_message_delivery.summary             IS '从正文提取的纯文本摘要，用于站内信列表和顶栏消息提醒';
COMMENT ON COLUMN sys_message_delivery.channel_code        IS '准备投递时确定的渠道账号编码；站内信为空';
COMMENT ON COLUMN sys_message_delivery.payload_snapshot    IS '外部渠道请求快照（JSON 对象）：邮件附件和 Logo 文件，短信模板编号、签名和参数';
COMMENT ON COLUMN sys_message_delivery.status              IS '状态：PENDING-待发送 SENDING-发送中 SUCCEEDED-成功 FAILED-失败 CANCELED-已取消 SKIPPED-未发送；SENDING 领取后 15 分钟仍未完成时可重新领取';
COMMENT ON COLUMN sys_message_delivery.attempt_count       IS '已尝试发送次数，达到 3 次仍失败记为 FAILED；人工重试时清零';
COMMENT ON COLUMN sys_message_delivery.next_attempt_at     IS '下次尝试发送时间';
COMMENT ON COLUMN sys_message_delivery.provider_message_id IS '服务商返回的消息ID';
COMMENT ON COLUMN sys_message_delivery.sent_at             IS '发送时间：站内信为写入时间，邮件和短信为渠道受理时间';
COMMENT ON COLUMN sys_message_delivery.last_error          IS '失败或未发送的原因';
COMMENT ON COLUMN sys_message_delivery.read_at             IS '已读时间，仅站内行；标为未读时清空';
COMMENT ON COLUMN sys_message_delivery.receipt_at          IS '回执时间，仅公告站内行';
COMMENT ON COLUMN sys_message_delivery.tenant_id           IS '租户ID，与所属消息一致，表示发送或发布所在的工作区；平台公告的个人行为 NULL';
COMMENT ON COLUMN sys_message_delivery.created_at          IS '创建时间';
COMMENT ON COLUMN sys_message_delivery.updated_at          IS '最后更新时间';

-- ============================================================
-- 十四、回收站
-- 记录各业务模块逻辑删除的单据与配置，按 RecycleBinHandler 恢复或彻底清理
-- 本表即回收记录，不设 deleted 列，也不绑定数据变更触发器；清理任务 panovaRecycleBinPurge 由执行器自动注册，调度元数据在独立调度库
-- ============================================================

-- ------------------------------------------------------------
-- sys_recycle_bin
-- ------------------------------------------------------------
CREATE TABLE sys_recycle_bin
(
    id               BIGINT       NOT NULL,
    workspace_type   SMALLINT     NOT NULL,
    biz_type         VARCHAR(64)  NOT NULL,
    biz_id           BIGINT       NOT NULL,
    biz_no           VARCHAR(128),
    biz_title        VARCHAR(255) NOT NULL,
    snapshot_summary JSONB,
    org_id           BIGINT,
    dept_id          BIGINT,
    deleted_at       TIMESTAMPTZ(6) NOT NULL,
    deleted_by       BIGINT,
    deleted_by_name  VARCHAR(64),
    expire_at        TIMESTAMPTZ(6),
    status           SMALLINT     NOT NULL DEFAULT 0,
    restored_at      TIMESTAMPTZ(6),
    restored_by      BIGINT,
    restored_by_name VARCHAR(64),
    tenant_id        BIGINT,
    created_at       TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by       BIGINT,
    created_by_name  VARCHAR(64),
    updated_at       TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by       BIGINT,
    updated_by_name  VARCHAR(64),
    version          INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT sys_recycle_bin_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_recycle_bin_workspace_type CHECK (workspace_type IN (1, 2)),
    CONSTRAINT ck_sys_recycle_bin_status CHECK (status IN (0, 1, 2))
);
-- 回收站列表按工作区和状态查看，最近删除的在前
CREATE INDEX idx_sys_recycle_bin_tenant_status_deleted_at
    ON sys_recycle_bin (tenant_id, status, deleted_at DESC);
CREATE INDEX idx_sys_recycle_bin_biz ON sys_recycle_bin (biz_type, biz_id);
-- 清理任务查找到期的可恢复记录
CREATE INDEX idx_sys_recycle_bin_status_expire_at ON sys_recycle_bin (status, expire_at);
COMMENT ON TABLE  sys_recycle_bin                  IS '通用数据回收站，记录逻辑删除的单据与配置、恢复摘要及清理状态';
COMMENT ON COLUMN sys_recycle_bin.id               IS '主键ID';
COMMENT ON COLUMN sys_recycle_bin.workspace_type   IS '工作区类型：1-平台后台 2-租户工作区';
COMMENT ON COLUMN sys_recycle_bin.biz_type         IS '业务类型编码，如 sales.order、system.announcement';
COMMENT ON COLUMN sys_recycle_bin.biz_id           IS '被删业务记录的主键ID';
COMMENT ON COLUMN sys_recycle_bin.biz_no           IS '业务单据编号或编码，便于检索';
COMMENT ON COLUMN sys_recycle_bin.biz_title        IS '业务展示标题或名称';
COMMENT ON COLUMN sys_recycle_bin.snapshot_summary IS '删除时留存的只读摘要（JSON 对象），不保存密钥或敏感明文';
COMMENT ON COLUMN sys_recycle_bin.org_id           IS '原记录所属组织ID，恢复时用于权限与归属校验';
COMMENT ON COLUMN sys_recycle_bin.dept_id          IS '原记录所属部门ID，恢复时用于权限与归属校验';
COMMENT ON COLUMN sys_recycle_bin.deleted_at       IS '逻辑删除时间';
COMMENT ON COLUMN sys_recycle_bin.deleted_by       IS '删除人ID';
COMMENT ON COLUMN sys_recycle_bin.deleted_by_name  IS '删除人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_recycle_bin.expire_at        IS '自动清理到期时间；为空表示永久保留';
COMMENT ON COLUMN sys_recycle_bin.status           IS '状态：0-可恢复 1-已恢复 2-已彻底清理';
COMMENT ON COLUMN sys_recycle_bin.restored_at      IS '恢复时间';
COMMENT ON COLUMN sys_recycle_bin.restored_by      IS '恢复人ID';
COMMENT ON COLUMN sys_recycle_bin.restored_by_name IS '恢复人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_recycle_bin.tenant_id        IS '租户ID；平台后台记录为 NULL';
COMMENT ON COLUMN sys_recycle_bin.created_at       IS '创建时间';
COMMENT ON COLUMN sys_recycle_bin.created_by       IS '创建人ID';
COMMENT ON COLUMN sys_recycle_bin.created_by_name  IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_recycle_bin.updated_at       IS '最后更新时间';
COMMENT ON COLUMN sys_recycle_bin.updated_by       IS '最后更新人ID';
COMMENT ON COLUMN sys_recycle_bin.updated_by_name  IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_recycle_bin.version          IS '乐观锁版本号';

-- ------------------------------------------------------------
-- sys_custom_field_def
-- 租户自定义字段元数据定义，按租户与业务实体隔离，走默认租户拦截器
-- ------------------------------------------------------------
CREATE TABLE sys_custom_field_def
(
    id              BIGINT         NOT NULL,
    entity_code     VARCHAR(64)    NOT NULL,
    field_key       VARCHAR(64)    NOT NULL,
    label           VARCHAR(64)    NOT NULL,
    field_type      VARCHAR(16)    NOT NULL,
    dict_code       VARCHAR(64),
    options_json    JSONB,
    required        BOOLEAN        NOT NULL DEFAULT FALSE,
    show_in_table         BOOLEAN        NOT NULL DEFAULT FALSE,
    filterable            BOOLEAN        NOT NULL DEFAULT FALSE,
    permission_controlled BOOLEAN        NOT NULL DEFAULT FALSE,
    sort                  INTEGER        NOT NULL DEFAULT 0,
    status          SMALLINT       NOT NULL DEFAULT 1,
    tenant_id       BIGINT         NOT NULL,
    created_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by      BIGINT,
    created_by_name VARCHAR(64),
    updated_at      TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by      BIGINT,
    updated_by_name VARCHAR(64),
    version         INTEGER        NOT NULL DEFAULT 0,
    deleted         SMALLINT       NOT NULL DEFAULT 0,
    CONSTRAINT sys_custom_field_def_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sys_custom_field_def_field_key
        CHECK (field_key ~ '^[a-z][a-z0-9_]{1,48}$'),
    CONSTRAINT ck_sys_custom_field_def_field_type
        CHECK (field_type IN ('TEXT', 'NUMBER', 'DECIMAL', 'DATE', 'BOOLEAN', 'SELECT', 'DICT')),
    CONSTRAINT ck_sys_custom_field_def_status CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_custom_field_def_deleted CHECK (deleted IN (0, 1))
);
CREATE UNIQUE INDEX uk_sys_custom_field_def_tenant_entity_key
    ON sys_custom_field_def (tenant_id, entity_code, field_key)
    WHERE deleted = 0;
CREATE INDEX idx_sys_custom_field_def_tenant_entity_sort
    ON sys_custom_field_def (tenant_id, entity_code, sort, id)
    WHERE deleted = 0;
COMMENT ON TABLE  sys_custom_field_def                 IS '租户自定义字段定义表，按实体编码维护扩展字段元数据';
COMMENT ON COLUMN sys_custom_field_def.id              IS '主键ID';
COMMENT ON COLUMN sys_custom_field_def.entity_code     IS '业务实体编码，对应已注册的自定义字段实体提供者';
COMMENT ON COLUMN sys_custom_field_def.field_key       IS '字段键，仅支持小写字母开头加小写字母、数字、下划线，长度 2~49，创建后不可修改';
COMMENT ON COLUMN sys_custom_field_def.label           IS '字段展示名称';
COMMENT ON COLUMN sys_custom_field_def.field_type      IS '字段类型：TEXT-文本 NUMBER-整数 DECIMAL-小数 DATE-日期 BOOLEAN-布尔 SELECT-单选 DICT-字典';
COMMENT ON COLUMN sys_custom_field_def.dict_code       IS '字典编码，仅 field_type = DICT 时有效';
COMMENT ON COLUMN sys_custom_field_def.options_json    IS '静态选项字符串数组（JSONB），仅 field_type = SELECT 时有效';
COMMENT ON COLUMN sys_custom_field_def.required        IS '是否必填';
COMMENT ON COLUMN sys_custom_field_def.show_in_table   IS '是否在列表表格中展示';
COMMENT ON COLUMN sys_custom_field_def.filterable            IS '是否开放高级筛选';
COMMENT ON COLUMN sys_custom_field_def.permission_controlled IS '是否纳入字段级权限管控（默认关闭）';
COMMENT ON COLUMN sys_custom_field_def.sort                  IS '排序值，越小越靠前';
COMMENT ON COLUMN sys_custom_field_def.status          IS '状态：0-停用 1-启用';
COMMENT ON COLUMN sys_custom_field_def.tenant_id       IS '租户ID，不允许为空';
COMMENT ON COLUMN sys_custom_field_def.created_at      IS '创建时间';
COMMENT ON COLUMN sys_custom_field_def.created_by      IS '创建人ID';
COMMENT ON COLUMN sys_custom_field_def.created_by_name IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_custom_field_def.updated_at      IS '最后更新时间';
COMMENT ON COLUMN sys_custom_field_def.updated_by      IS '最后更新人ID';
COMMENT ON COLUMN sys_custom_field_def.updated_by_name IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sys_custom_field_def.version         IS '乐观锁版本号';
COMMENT ON COLUMN sys_custom_field_def.deleted         IS '逻辑删除：0-未删除 1-已删除';

CREATE TRIGGER trg_sys_custom_field_def_change AFTER INSERT OR UPDATE OR DELETE ON sys_custom_field_def
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();
