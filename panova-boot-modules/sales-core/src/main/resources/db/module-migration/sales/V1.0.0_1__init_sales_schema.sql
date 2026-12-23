-- ============================================================
-- Panova Boot Sales V1.0.0_1 - 销售订单表结构
-- 租户约定 : sls_order 必须经过租户隔离拦截器，不得加入忽略表
-- ============================================================

CREATE TABLE sls_order
(
    id                 BIGINT         NOT NULL,
    org_id             BIGINT         NOT NULL,
    dept_id            BIGINT         NOT NULL,
    bill_no            VARCHAR(32)    NOT NULL,
    bill_type          VARCHAR(32)    NOT NULL,
    amount             NUMERIC(18, 2) NOT NULL DEFAULT 0,
    remark             VARCHAR(256),
    status             VARCHAR(16)    NOT NULL DEFAULT 'DRAFT',
    approval_submitted BOOLEAN        DEFAULT FALSE,
    ext_fields         JSONB          NOT NULL DEFAULT '{}'::jsonb,
    tenant_id          BIGINT         NOT NULL,
    created_at         TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    created_by         BIGINT,
    created_by_name    VARCHAR(64),
    updated_at         TIMESTAMPTZ(6) NOT NULL DEFAULT NOW(),
    updated_by         BIGINT,
    updated_by_name    VARCHAR(64),
    version            INTEGER        NOT NULL DEFAULT 0,
    deleted            SMALLINT       NOT NULL DEFAULT 0,
    CONSTRAINT sls_order_pkey PRIMARY KEY (id),
    CONSTRAINT ck_sls_order_bill_type
        CHECK (bill_type IN ('STANDARD', 'SAMPLE', 'AFTER_SALE')),
    CONSTRAINT ck_sls_order_status
        CHECK (status IN ('DRAFT', 'PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_sls_order_deleted CHECK (deleted IN (0, 1))
);
-- 订单号由编码规则 sales.order 生成且不回收，唯一索引覆盖已删除订单
CREATE UNIQUE INDEX uk_sls_order_tenant_bill_no
    ON sls_order (tenant_id, bill_no);
CREATE INDEX idx_sls_order_tenant_org
    ON sls_order (tenant_id, org_id)
    WHERE deleted = 0;
CREATE INDEX idx_sls_order_tenant_dept
    ON sls_order (tenant_id, dept_id)
    WHERE deleted = 0;
CREATE INDEX idx_sls_order_tenant_created_by
    ON sls_order (tenant_id, created_by)
    WHERE deleted = 0;
CREATE INDEX idx_sls_order_tenant_created_at
    ON sls_order (tenant_id, created_at DESC)
    WHERE deleted = 0;
CREATE INDEX idx_sls_order_ext_fields
    ON sls_order USING GIN (ext_fields)
    WHERE deleted = 0;

COMMENT ON TABLE  sls_order                    IS '销售订单表';
COMMENT ON COLUMN sls_order.id                 IS '主键ID';
COMMENT ON COLUMN sls_order.org_id             IS '所属组织ID，关联 sys_org.id';
COMMENT ON COLUMN sls_order.dept_id            IS '所属部门ID，关联 sys_dept.id';
COMMENT ON COLUMN sls_order.bill_no            IS '单据号，由编码规则 sales.order 生成，租户内唯一，已删除订单的单号不复用';
COMMENT ON COLUMN sls_order.bill_type          IS '单据类型：STANDARD-标准订单 SAMPLE-样品订单 AFTER_SALE-售后订单';
COMMENT ON COLUMN sls_order.amount             IS '订单金额';
COMMENT ON COLUMN sls_order.remark             IS '备注';
COMMENT ON COLUMN sls_order.status             IS '业务状态：DRAFT-草稿 PENDING-待审核 APPROVED-已审核 REJECTED-已拒绝；未装配审批实现时拒绝提交并保持原状态；已装配实现时，STARTED 改为待审核，AUTO_APPROVED、NO_FLOW 改为已审核，审批中由结果回写；草稿和已拒绝可编辑、删除和提交审批，待审核和已审核只读';
COMMENT ON COLUMN sls_order.approval_submitted IS '是否曾经送审，未知时删除前须向工作流确认';
COMMENT ON COLUMN sls_order.ext_fields         IS '租户自定义扩展字段（JSONB）';
COMMENT ON COLUMN sls_order.tenant_id          IS '租户ID，不允许为空';
COMMENT ON COLUMN sls_order.created_at         IS '创建时间';
COMMENT ON COLUMN sls_order.created_by         IS '创建人ID';
COMMENT ON COLUMN sls_order.created_by_name    IS '创建人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sls_order.updated_at         IS '最后更新时间';
COMMENT ON COLUMN sls_order.updated_by         IS '最后更新人ID';
COMMENT ON COLUMN sls_order.updated_by_name    IS '最后更新人姓名（冗余，避免关联查询）';
COMMENT ON COLUMN sls_order.version            IS '乐观锁版本号';
COMMENT ON COLUMN sls_order.deleted            IS '逻辑删除：0-未删除 1-已删除';

-- 捕获函数由系统初始化脚本创建，订单表建成后绑定触发器
CREATE TRIGGER trg_sls_order_change AFTER INSERT OR UPDATE OR DELETE ON sls_order
    FOR EACH ROW EXECUTE FUNCTION log_data_change_capture();
