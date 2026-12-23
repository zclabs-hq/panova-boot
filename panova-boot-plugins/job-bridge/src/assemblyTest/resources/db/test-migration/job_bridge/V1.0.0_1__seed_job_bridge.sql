INSERT INTO sys_message_template (id, code, deleted)
SELECT 2004, 'job.task.failed', 0
WHERE NOT EXISTS (SELECT 1 FROM sys_message_template WHERE code = 'job.task.failed');
