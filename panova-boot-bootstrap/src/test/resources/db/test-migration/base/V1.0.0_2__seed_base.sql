INSERT INTO sys_dict (id, code, name, tenant_id, deleted)
SELECT 1, 'file_business_source', '文件来源', NULL, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict WHERE code = 'file_business_source');

INSERT INTO sys_code_rule (id, rule_code, deleted)
SELECT 1002, 'system.announcement', 0
WHERE NOT EXISTS (SELECT 1 FROM sys_code_rule WHERE rule_code = 'system.announcement');

INSERT INTO sys_message_template (id, code, deleted)
SELECT 2001, 'auth.identity-changed', 0
WHERE NOT EXISTS (SELECT 1 FROM sys_message_template WHERE code = 'auth.identity-changed');
