-- ============================================================
-- Panova Boot Sales V1.0.0_2 - 销售订单初始数据
-- 销售单号编码规则、销售字典、文件来源扩展项与订单菜单
-- ============================================================

-- ------------------------------------------------------------
-- 1. 销售单据编码规则
-- ------------------------------------------------------------
INSERT INTO sys_code_rule (id, rule_code, rule_name, max_length, variables, segments, reset_cycle,
                           sequence_dimensions, date_source, overflow_policy, status, tenant_id)
SELECT seed.id, seed.rule_code, seed.rule_name, seed.max_length, seed.variables, seed.segments, seed.reset_cycle,
       '[]'::jsonb, 'CURRENT_DATE', 'EXPAND', 1, NULL
FROM (VALUES
    (25165824005::BIGINT, 'sales.order', 'code.rule.sales.order', 32,
     '[{"code": "billType", "name": "code.var.bill-type"}]'::jsonb,
     '[{"type": "TEXT", "value": "SO"}, {"type": "DATE", "format": "yyyyMMdd"}, {"type": "SEQUENCE", "length": 4, "start": 1, "step": 1, "padding": true}]'::jsonb,
     'DAY')
) AS seed(id, rule_code, rule_name, max_length, variables, segments, reset_cycle)
WHERE NOT EXISTS (
    SELECT 1 FROM sys_code_rule r
    WHERE r.rule_code = seed.rule_code
      AND r.tenant_id IS NULL
      AND r.deleted = 0
);

-- ------------------------------------------------------------
-- 2. 销售字典与字典项
-- ------------------------------------------------------------
INSERT INTO sys_dict (id, name, code, description, builtin, sort, status, tenant_id)
SELECT seed.id, seed.name, seed.code, seed.description, seed.builtin, seed.sort, 1, NULL
FROM (VALUES
    (33554432082::BIGINT, '销售单据类型', 'sales_bill_type', '销售订单单据类型：标准 / 样品 / 售后', 10070, 1),
    (33554432083::BIGINT, '销售订单状态', 'sales_order_status', '销售订单的审批状态', 10740, 1)
) AS seed(id, name, code, description, sort, builtin)
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict d
    WHERE d.code = seed.code
      AND d.tenant_id IS NULL
      AND d.deleted = 0
);

INSERT INTO sys_dict_item (id, dict_id, dict_code, label, value, description, extra, builtin, sort, status)
SELECT seed.id, d.id, d.code, seed.label, seed.value, seed.description, seed.extra, seed.builtin, seed.sort, 1
FROM (VALUES
    (37748736392::BIGINT, 'sales_bill_type', '标准订单', 'STANDARD', NULL, '{"en-US":"Standard"}', 10, 1),
    (37748736393::BIGINT, 'sales_bill_type', '样品单', 'SAMPLE', NULL, '{"en-US":"Sample"}', 20, 1),
    (37748736394::BIGINT, 'sales_bill_type', '售后单', 'AFTER_SALE', NULL, '{"en-US":"After-sale"}', 30, 1),
    (37748736395::BIGINT, 'file_business_source', '销售订单', 'sales:order', NULL, '{"en-US":"Sales order"}', 10, 1),
    (37748736396::BIGINT, 'sales_order_status', '草稿', 'DRAFT', NULL, '{"en-US":"Draft","color":"muted"}', 10, 1),
    (37748736397::BIGINT, 'sales_order_status', '待审核', 'PENDING', NULL, '{"en-US":"Pending","color":"info"}', 20, 1),
    (37748736398::BIGINT, 'sales_order_status', '已审核', 'APPROVED', NULL, '{"en-US":"Audited","color":"success"}', 30, 1),
    (37748736399::BIGINT, 'sales_order_status', '已拒绝', 'REJECTED', NULL, '{"en-US":"Rejected","color":"destructive"}', 40, 1)
) AS seed(id, dict_code, label, value, description, extra, sort, builtin)
JOIN sys_dict d
  ON d.code = seed.dict_code
 AND d.tenant_id IS NULL
 AND d.deleted = 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item i
    WHERE i.dict_id = d.id
      AND i.value = seed.value
      AND i.deleted = 0
);

-- ------------------------------------------------------------
-- 3. 订单菜单：订单管理目录与示例销售订单页面
-- ------------------------------------------------------------
INSERT INTO sys_menu (id, parent_id, name, type, i18n_key, route_name, route_path, component, icon, permission,
                      group_label, menu_domains, plugin_id, keep_alive, visible, sort, status)
SELECT seed.id, seed.parent_id, seed.name, seed.type, seed.i18n_key, seed.route_name, seed.route_path, seed.component,
       seed.icon, seed.permission, seed.group_label, seed.menu_domains, seed.plugin_id, seed.keep_alive, seed.visible,
       seed.sort, seed.status
FROM (VALUES
    -- 订单管理
    (41943040246::BIGINT, 0::BIGINT, '订单管理', 0, 'route.order.title', 'Order', '/order', NULL, 'ShoppingCart', NULL, 'nav.group.business', '[2]', NULL, 0, 1, 100, 1),
    (41943040247, 41943040246, '销售订单', 1, 'route.order.sales', 'SalesOrder', '/order/sales', 'order/sales/index', 'ClipboardList', NULL, NULL, '[2]', 'sales', 1, 1, 10, 1),
    (41943040248, 41943040247, '销售订单-列表', 2, 'menuButton.salesOrderPage', NULL, NULL, NULL, NULL, 'sls:order:page', NULL, '[2]', NULL, 0, 1, 10, 1),
    (41943040249, 41943040247, '销售订单-详情', 2, 'menuButton.salesOrderDetail', NULL, NULL, NULL, NULL, 'sls:order:detail', NULL, '[2]', NULL, 0, 1, 20, 1),
    (41943040250, 41943040247, '销售订单-新增', 2, 'menuButton.salesOrderCreate', NULL, NULL, NULL, NULL, 'sls:order:create', NULL, '[2]', NULL, 0, 1, 30, 1),
    (41943040251, 41943040247, '销售订单-编辑', 2, 'menuButton.salesOrderUpdate', NULL, NULL, NULL, NULL, 'sls:order:update', NULL, '[2]', NULL, 0, 1, 40, 1),
    (41943040252, 41943040247, '销售订单-提交审批', 2, 'menuButton.salesOrderAudit', NULL, NULL, NULL, NULL, 'sls:order:audit', NULL, '[2]', NULL, 0, 1, 50, 1),
    (41943040253, 41943040247, '销售订单-导入订单', 2, 'menuButton.salesOrderImport', NULL, NULL, NULL, NULL, 'sls:order:import', NULL, '[2]', NULL, 0, 1, 55, 1),
    (41943040254, 41943040247, '销售订单-导出单据', 2, 'menuButton.salesOrderExport', NULL, NULL, NULL, NULL, 'sls:order:export', NULL, '[2]', NULL, 0, 1, 56, 1),
    (41943040292, 41943040247, '销售订单-导出数据', 2, 'menuButton.salesOrderExportData', NULL, NULL, NULL, NULL, 'sls:order:export-data', NULL, '[2]', NULL, 0, 1, 57, 1),
    (41943040255, 41943040247, '销售订单-操作记录', 2, 'menuButton.salesOrderOperationLog', NULL, NULL, NULL, NULL, 'log:operation-history:view', NULL, '[2]', NULL, 0, 1, 60, 1),
    (41943040256, 41943040247, '销售订单-附件', 2, 'menuButton.salesOrderAttachment', NULL, NULL, NULL, NULL, 'sys:business-file:view,sys:business-file:upload,sys:business-file:delete', NULL, '[2]', NULL, 0, 1, 70, 1),
    (41943040257, 41943040247, '销售订单-删除', 2, 'menuButton.salesOrderDelete', NULL, NULL, NULL, NULL, 'sls:order:delete', NULL, '[2]', NULL, 0, 1, 80, 1)
) AS seed(id, parent_id, name, type, i18n_key, route_name, route_path, component, icon, permission,
          group_label, menu_domains, plugin_id, keep_alive, visible, sort, status)
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu m
    WHERE m.id = seed.id
);

-- ------------------------------------------------------------
-- 4. Pro、Enterprise 套餐开通订单菜单
-- ------------------------------------------------------------
UPDATE sys_tenant_plan p
SET menu_ids = (
    SELECT jsonb_agg(DISTINCT item ORDER BY item)
    FROM jsonb_array_elements(p.menu_ids || '[41943040246, 41943040247]'::jsonb) AS item
)
WHERE p.code IN ('pro', 'enterprise')
  AND p.deleted = 0;
