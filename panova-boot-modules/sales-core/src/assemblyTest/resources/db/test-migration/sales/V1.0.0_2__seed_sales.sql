INSERT INTO sys_code_rule (id, rule_code, deleted)
SELECT 1001, 'sales.order', 0
WHERE NOT EXISTS (SELECT 1 FROM sys_code_rule WHERE rule_code = 'sales.order');

INSERT INTO sys_dict (id, code, name, tenant_id, deleted)
SELECT 808, 'sales_bill_type', '销售单据类型', NULL, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict WHERE code = 'sales_bill_type');

INSERT INTO sys_dict_item (id, dict_id, dict_code, label, val, deleted)
SELECT 923, d.id, d.code, '销售订单', 'sales:order', 0
FROM sys_dict d
WHERE d.code = 'file_business_source'
  AND NOT EXISTS (SELECT 1 FROM sys_dict_item i WHERE i.dict_id = d.id AND i.val = 'sales:order');
