-- ============================================================
-- Panova Boot Job Bridge V1.0.0_1 - 任务调度桥接初始数据
-- 任务失败告警预置模板、调度字典与字典项、任务调度菜单（独立调度表由 panova-job-server 管理）
-- ============================================================

-- ------------------------------------------------------------
-- 1. 任务失败告警预置模板
-- ------------------------------------------------------------
INSERT INTO sys_message_template (id, code, name, locales, default_locale, contents, tenant_id)
SELECT seed.id, seed.code, seed.name, seed.locales, seed.default_locale, seed.contents, NULL
FROM (VALUES
    (29360128022::BIGINT, 'job.task.failed', 'message.scene.job.task.failed', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"EMAIL":{"zh-CN":{"title":"【{{systemName}}】任务执行失败：{{taskDesc}}","body":"<p>以下定时任务执行失败&#xff0c;请及时处理。</p>\n<ul><li>任务名称&#xff1a;{{taskDesc}}</li><li>任务 ID&#xff1a;{{taskId}}</li><li>执行器&#xff1a;{{executorName}}</li><li>执行记录 ID&#xff1a;{{executionId}}</li><li>失败原因&#xff1a;{{alarmContent}}</li></ul>\n<p>执行日志可在「任务调度」的「执行记录」中按任务 ID 筛选查看。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Job failed: {{taskDesc}}","body":"<p>The following scheduled job failed. Please look into it.</p>\n<ul><li>Job name: {{taskDesc}}</li><li>Job ID: {{taskId}}</li><li>Executor: {{executorName}}</li><li>Execution ID: {{executionId}}</li><li>Reason: {{alarmContent}}</li></ul>\n<p>Execution logs are available under Job Scheduling &gt; Execution Logs, filtered by job ID.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb)
) AS seed(id, code, name, locales, default_locale, contents)
WHERE NOT EXISTS (
    SELECT 1 FROM sys_message_template t
    WHERE t.code = seed.code
      AND t.tenant_id IS NULL
);

-- ------------------------------------------------------------
-- 2. 调度字典与字典项
-- ------------------------------------------------------------
INSERT INTO sys_dict (id, name, code, description, builtin, sort, status, tenant_id)
SELECT seed.id, seed.name, seed.code, seed.description, seed.builtin, seed.sort, 1, NULL
FROM (VALUES
    (33554432084::BIGINT, '执行器地址类型', 'job_address_mode', '自动注册或手动录入执行器地址', 10570, 1),
    (33554432085::BIGINT, '调度执行结果', 'job_log_status', '调度记录的执行结果', 10580, 1),
    (33554432086::BIGINT, '调度记录清理方式', 'job_log_clear_strategy', '按时间或保留条数清理调度记录', 10590, 1),
    (33554432087::BIGINT, '调度状态', 'job_trigger_status', '任务是否参与调度', 10600, 1),
    (33554432088::BIGINT, '调度类型', 'job_schedule_type', '不调度、CRON 或固定频率', 10610, 1),
    (33554432089::BIGINT, '调度过期策略', 'job_misfire_strategy', '错过调度时间后的处理方式', 10620, 1),
    (33554432090::BIGINT, '路由策略', 'job_route_strategy', '多个执行器时选择哪一个执行', 10630, 1),
    (33554432091::BIGINT, '阻塞处理策略', 'job_block_strategy', '上一次调度未结束时的处理方式', 10640, 1),
    (33554432092::BIGINT, '运行模式', 'job_glue_type', 'Bean 或各类脚本', 10650, 1)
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
    (37748736400::BIGINT, 'job_address_mode', '自动注册', '0', NULL, '{"en-US":"Auto registration"}', 10, 1),
    (37748736401::BIGINT, 'job_address_mode', '手动录入', '1', NULL, '{"en-US":"Manual addresses"}', 20, 1),
    (37748736402::BIGINT, 'job_log_status', '成功', '1', NULL, '{"en-US":"Success"}', 10, 1),
    (37748736403::BIGINT, 'job_log_status', '失败', '2', NULL, '{"en-US":"Failed"}', 20, 1),
    (37748736404::BIGINT, 'job_log_status', '运行中', '3', NULL, '{"en-US":"Running"}', 30, 1),
    (37748736405::BIGINT, 'job_log_clear_strategy', '一个月以前', '1', NULL, '{"en-US":"Older than one month"}', 10, 1),
    (37748736406::BIGINT, 'job_log_clear_strategy', '三个月以前', '2', NULL, '{"en-US":"Older than three months"}', 20, 1),
    (37748736407::BIGINT, 'job_log_clear_strategy', '六个月以前', '3', NULL, '{"en-US":"Older than six months"}', 30, 1),
    (37748736408::BIGINT, 'job_log_clear_strategy', '一年以前', '4', NULL, '{"en-US":"Older than one year"}', 40, 1),
    (37748736409::BIGINT, 'job_log_clear_strategy', '保留最近 1000 条', '5', NULL, '{"en-US":"Keep latest 1,000"}', 50, 1),
    (37748736410::BIGINT, 'job_log_clear_strategy', '保留最近 10000 条', '6', NULL, '{"en-US":"Keep latest 10,000"}', 60, 1),
    (37748736411::BIGINT, 'job_log_clear_strategy', '保留最近 30000 条', '7', NULL, '{"en-US":"Keep latest 30,000"}', 70, 1),
    (37748736412::BIGINT, 'job_log_clear_strategy', '保留最近 100000 条', '8', NULL, '{"en-US":"Keep latest 100,000"}', 80, 1),
    (37748736413::BIGINT, 'job_log_clear_strategy', '全部记录', '9', NULL, '{"en-US":"All logs"}', 90, 1),
    (37748736414::BIGINT, 'job_trigger_status', '已启用', '1', NULL, '{"en-US":"Enabled"}', 30, 1),
    (37748736415::BIGINT, 'job_trigger_status', '已停止', '0', NULL, '{"en-US":"Stopped"}', 20, 1),
    (37748736416::BIGINT, 'job_trigger_status', '未指定', '-1', NULL, '{"en-US":"Unspecified"}', 10, 1),
    (37748736417::BIGINT, 'job_schedule_type', '无定时', 'NONE', NULL, '{"en-US":"No schedule"}', 10, 1),
    (37748736418::BIGINT, 'job_schedule_type', 'Cron 表达式', 'CRON', NULL, '{"en-US":"Cron expression"}', 20, 1),
    (37748736419::BIGINT, 'job_schedule_type', '固定间隔', 'FIX_RATE', NULL, '{"en-US":"Fixed interval"}', 30, 1),
    (37748736420::BIGINT, 'job_misfire_strategy', '跳过', 'DO_NOTHING', NULL, '{"en-US":"Skip"}', 10, 1),
    (37748736421::BIGINT, 'job_misfire_strategy', '补执行一次', 'FIRE_ONCE_NOW', NULL, '{"en-US":"Run once"}', 20, 1),
    (37748736422::BIGINT, 'job_route_strategy', '第一个', 'FIRST', NULL, '{"en-US":"First"}', 10, 1),
    (37748736423::BIGINT, 'job_route_strategy', '最后一个', 'LAST', NULL, '{"en-US":"Last"}', 20, 1),
    (37748736424::BIGINT, 'job_route_strategy', '轮询', 'ROUND', NULL, '{"en-US":"Round robin"}', 30, 1),
    (37748736425::BIGINT, 'job_route_strategy', '随机', 'RANDOM', NULL, '{"en-US":"Random"}', 40, 1),
    (37748736426::BIGINT, 'job_route_strategy', '一致性哈希', 'CONSISTENT_HASH', NULL, '{"en-US":"Consistent hash"}', 50, 1),
    (37748736427::BIGINT, 'job_route_strategy', '最不经常使用', 'LEAST_FREQUENTLY_USED', NULL, '{"en-US":"Least frequently used"}', 60, 1),
    (37748736428::BIGINT, 'job_route_strategy', '最近最少使用', 'LEAST_RECENTLY_USED', NULL, '{"en-US":"Least recently used"}', 70, 1),
    (37748736429::BIGINT, 'job_route_strategy', '故障转移', 'FAILOVER', NULL, '{"en-US":"Failover"}', 80, 1),
    (37748736430::BIGINT, 'job_route_strategy', '忙碌转移', 'BUSYOVER', NULL, '{"en-US":"Busy transfer"}', 90, 1),
    (37748736431::BIGINT, 'job_route_strategy', '分片广播', 'SHARDING_BROADCAST', NULL, '{"en-US":"Sharding broadcast"}', 100, 1),
    (37748736432::BIGINT, 'job_block_strategy', '单机串行', 'SERIAL_EXECUTION', NULL, '{"en-US":"Serial execution"}', 10, 1),
    (37748736433::BIGINT, 'job_block_strategy', '丢弃后续调度', 'DISCARD_LATER', NULL, '{"en-US":"Discard later"}', 20, 1),
    (37748736434::BIGINT, 'job_block_strategy', '覆盖之前调度', 'COVER_EARLY', NULL, '{"en-US":"Replace earlier"}', 30, 1),
    (37748736435::BIGINT, 'job_glue_type', 'Bean 任务', 'BEAN', NULL, '{"en-US":"Bean task"}', 10, 1),
    (37748736436::BIGINT, 'job_glue_type', 'Java（GLUE）', 'GLUE_GROOVY', NULL, '{"en-US":"Java (GLUE)"}', 20, 1),
    (37748736437::BIGINT, 'job_glue_type', 'Shell', 'GLUE_SHELL', NULL, '{"en-US":"Shell"}', 30, 1),
    (37748736438::BIGINT, 'job_glue_type', 'Python 3', 'GLUE_PYTHON', NULL, '{"en-US":"Python 3"}', 40, 1),
    (37748736439::BIGINT, 'job_glue_type', 'Python 2', 'GLUE_PYTHON2', NULL, '{"en-US":"Python 2"}', 50, 1),
    (37748736440::BIGINT, 'job_glue_type', 'Node.js', 'GLUE_NODEJS', NULL, '{"en-US":"Node.js"}', 60, 1),
    (37748736441::BIGINT, 'job_glue_type', 'PowerShell', 'GLUE_POWERSHELL', NULL, '{"en-US":"PowerShell"}', 70, 1),
    (37748736442::BIGINT, 'job_glue_type', 'PHP', 'GLUE_PHP', NULL, '{"en-US":"PHP"}', 80, 1)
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
-- 3. 任务调度菜单：挂在核心“系统管理”下，仅平台后台可用
-- ------------------------------------------------------------
INSERT INTO sys_menu (id, parent_id, name, type, i18n_key, route_name, route_path, component, icon, permission,
                      group_label, menu_domains, plugin_id, keep_alive, visible, sort, status)
SELECT seed.id, seed.parent_id, seed.name, seed.type, seed.i18n_key, seed.route_name, seed.route_path, seed.component,
       seed.icon, seed.permission, seed.group_label, seed.menu_domains, seed.plugin_id, seed.keep_alive, seed.visible,
       seed.sort, seed.status
FROM (VALUES
    (41943040266::BIGINT, 41943040067::BIGINT, '任务调度', 0, 'route.system.jobSchedule', 'SystemJobSchedule', '/system/job-schedule', NULL, 'CalendarClock', NULL, NULL, '[1]', 'job', 0, 1, 130, 1),
    (41943040267, 41943040266, '调度概览', 1, 'route.system.jobOverview', 'SystemJobOverview', '/system/job-schedule/overview', 'system/job-schedule/overview/index', 'Activity', NULL, NULL, '[1]', 'job', 1, 1, 10, 1),
    (41943040268, 41943040267, '调度概览-查看', 2, 'menuButton.jobOverviewView', NULL, NULL, NULL, NULL, 'job:overview:view', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040269, 41943040266, '任务管理', 1, 'route.system.jobJobs', 'SystemJobJobs', '/system/job-schedule/jobs', 'system/job-schedule/jobs/index', 'ListTodo', NULL, NULL, '[1]', 'job', 1, 1, 20, 1),
    (41943040270, 41943040269, '任务-列表', 2, 'menuButton.jobTaskPage', NULL, NULL, NULL, NULL, 'job:task:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040271, 41943040269, '任务-新增', 2, 'menuButton.jobTaskCreate', NULL, NULL, NULL, NULL, 'job:task:create', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040272, 41943040269, '任务-编辑', 2, 'menuButton.jobTaskUpdate', NULL, NULL, NULL, NULL, 'job:task:update', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040273, 41943040269, '任务-启动调度', 2, 'menuButton.jobTaskStart', NULL, NULL, NULL, NULL, 'job:task:start', NULL, '[1]', NULL, 0, 1, 40, 1),
    (41943040274, 41943040269, '任务-停止调度', 2, 'menuButton.jobTaskStop', NULL, NULL, NULL, NULL, 'job:task:stop', NULL, '[1]', NULL, 0, 1, 50, 1),
    (41943040275, 41943040269, '任务-手动执行', 2, 'menuButton.jobTaskTrigger', NULL, NULL, NULL, NULL, 'job:task:trigger', NULL, '[1]', NULL, 0, 1, 60, 1),
    (41943040276, 41943040269, '任务-预览下次执行时间', 2, 'menuButton.jobTaskNextTime', NULL, NULL, NULL, NULL, 'job:task:next-time', NULL, '[1]', NULL, 0, 1, 70, 1),
    (41943040277, 41943040269, '任务-查看 GLUE 源码', 2, 'menuButton.jobGlueRead', NULL, NULL, NULL, NULL, 'job:glue:read', NULL, '[1]', NULL, 0, 1, 80, 1),
    (41943040278, 41943040269, '任务-保存 GLUE 源码', 2, 'menuButton.jobGlueSave', NULL, NULL, NULL, NULL, 'job:glue:save', NULL, '[1]', NULL, 0, 1, 90, 1),
    (41943040279, 41943040269, '任务-GLUE 历史版本', 2, 'menuButton.jobGlueHistory', NULL, NULL, NULL, NULL, 'job:glue:history', NULL, '[1]', NULL, 0, 1, 100, 1),
    (41943040280, 41943040269, '任务-删除', 2, 'menuButton.jobTaskDelete', NULL, NULL, NULL, NULL, 'job:task:delete', NULL, '[1]', NULL, 0, 1, 110, 1),
    (41943040281, 41943040266, '执行记录', 1, 'route.system.jobLogs', 'SystemJobLogs', '/system/job-schedule/records', 'system/job-schedule/records/index', 'ListChecks', NULL, NULL, '[1]', 'job', 1, 1, 30, 1),
    (41943040282, 41943040281, '执行记录-列表', 2, 'menuButton.jobLogPage', NULL, NULL, NULL, NULL, 'job:log:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040283, 41943040281, '执行记录-查看日志', 2, 'menuButton.jobLogRead', NULL, NULL, NULL, NULL, 'job:log:read', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040284, 41943040281, '执行记录-终止执行', 2, 'menuButton.jobLogKill', NULL, NULL, NULL, NULL, 'job:log:kill', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040285, 41943040281, '执行记录-清理', 2, 'menuButton.jobLogClear', NULL, NULL, NULL, NULL, 'job:log:clear', NULL, '[1]', NULL, 0, 1, 40, 1),
    (41943040286, 41943040266, '执行器管理', 1, 'route.system.jobGroups', 'SystemJobGroups', '/system/job-schedule/groups', 'system/job-schedule/groups/index', 'Server', NULL, NULL, '[1]', 'job', 1, 1, 40, 1),
    (41943040287, 41943040286, '执行器-列表', 2, 'menuButton.jobExecutorPage', NULL, NULL, NULL, NULL, 'job:executor:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040288, 41943040286, '执行器-新增', 2, 'menuButton.jobExecutorCreate', NULL, NULL, NULL, NULL, 'job:executor:create', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040289, 41943040286, '执行器-编辑', 2, 'menuButton.jobExecutorUpdate', NULL, NULL, NULL, NULL, 'job:executor:update', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040290, 41943040286, '执行器-删除', 2, 'menuButton.jobExecutorDelete', NULL, NULL, NULL, NULL, 'job:executor:delete', NULL, '[1]', NULL, 0, 1, 40, 1)
) AS seed(id, parent_id, name, type, i18n_key, route_name, route_path, component, icon, permission,
          group_label, menu_domains, plugin_id, keep_alive, visible, sort, status)
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu m
    WHERE m.id = seed.id
);
