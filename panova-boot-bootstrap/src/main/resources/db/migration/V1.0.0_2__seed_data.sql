-- ============================================================
-- Panova Boot V1.0.0_2 - 底座初始数据
-- 创建平台内置角色、admin 用户、ACCOUNT 登录身份和管理员角色绑定，
-- 以及默认文件存储、系统编码规则、系统消息预置模板、底座字典项、核心菜单与内置套餐；
-- 业务模块的编码规则、预置模板、字典、菜单与调度任务由各自模块迁移负责
-- 约定 : 种子 ID 沿用雪花位结构，时间段固定在纪元 2024-01-01 当天，运行期生成的雪花 ID 都比它大，不会冲突：
--        ID = (偏移毫秒 << 22) | 序号，机器位取 0，序号从 1 开始，每毫秒最多 4095 个，超出时进到下一毫秒
--        偏移毫秒按表分配：sys_role 1000、sys_user 2000、sys_identity 3000、sys_user_role 4000、
--        sys_file_storage 5000、sys_code_rule 6000、sys_message_template 7000、sys_dict 8000、
--        sys_dict_item 9000、sys_menu 10000、sys_role_menu 11000、sys_tenant_plan 12000；
--        各模块种子与底座共用同一张表的号段，新增时取该表已用的最大序号加 1，新表顺延 13000 起
--        全部 INSERT 走 WHERE NOT EXISTS，重复执行安全
-- ============================================================

-- ------------------------------------------------------------
-- 1. 平台角色 PLATFORM_ADMIN（tenant_id = NULL）
-- ------------------------------------------------------------
INSERT INTO sys_role (id, name, code, description, builtin, sort, status, tenant_id,
                      created_at, created_by, created_by_name,
                      updated_at, updated_by, updated_by_name,
                      version, deleted)
SELECT
    4194304001::BIGINT,
    '平台管理员',
    'PLATFORM_ADMIN',
    '平台内置管理员，负责维护租户和平台资源',
    1, 0, 1, NULL,
    NOW(), 0, 'system',
    NOW(), 0, 'system',
    0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role r
    WHERE r.deleted = 0
      AND r.code = 'PLATFORM_ADMIN'
      AND r.tenant_id IS NULL
);

-- ------------------------------------------------------------
-- 2. 平台基础角色 COMMON_USER（tenant_id = NULL）
--    新用户创建后由后端 SysUserService.assignDefaultRole 自动绑定，保证登录即有基础能力；
--    此处仅建角色，菜单授权由 rbac-replay 按角色菜单基线导入（迁移期菜单尚未建立）
-- ------------------------------------------------------------
INSERT INTO sys_role (id, name, code, description, builtin, sort, status, tenant_id,
                      created_at, created_by, created_by_name,
                      updated_at, updated_by, updated_by_name,
                      version, deleted)
SELECT
    4194304002::BIGINT,
    '普通用户',
    'COMMON_USER',
    '内置基础角色，新用户默认绑定；仅持有登录与个人资料相关的基础能力',
    1, 1, 1, NULL,
    NOW(), 0, 'system',
    NOW(), 0, 'system',
    0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role r
    WHERE r.deleted = 0
      AND r.code = 'COMMON_USER'
      AND r.tenant_id IS NULL
);

-- ------------------------------------------------------------
-- 3. 内置 admin 用户；初始密码 Admin@123456，首次登录不强制改密，部署后应尽快修改
-- ------------------------------------------------------------
INSERT INTO sys_user (id, account, nickname, real_name, gender, status, password_change_required,
                      created_at, created_by, created_by_name,
                      updated_at, updated_by, updated_by_name,
                      version, deleted)
SELECT
    8388608001::BIGINT,
    'admin',
    '管理员',
    '系统管理员',
    0, 1, 0,
    NOW(), 0, 'system',
    NOW(), 0, 'system',
    0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_user u
    WHERE u.account = 'admin'
      AND u.deleted = 0
);

-- ------------------------------------------------------------
-- 4. admin 的 ACCOUNT 登录身份；credential = BCrypt(SHA-256('Admin@123456'))
-- ------------------------------------------------------------
INSERT INTO sys_identity (id, user_id, identity_type, identifier, credential,
                          verified_flag, verified_at, status,
                          created_at, created_by, created_by_name,
                          updated_at, updated_by, updated_by_name,
                          version, deleted)
SELECT
    12582912001::BIGINT,
    u.id,
    'ACCOUNT',
    'admin',
    '$2a$10$qv61l08lDYiMcuO7hoq.Gu1EsBBPbkE90keIk3SVv4DZDnFpg8/vu',
    1, NOW(), 1,
    NOW(), 0, 'system',
    NOW(), 0, 'system',
    0, 0
FROM sys_user u
WHERE u.account = 'admin'
  AND u.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM sys_identity i
      WHERE i.user_id = u.id
        AND i.identity_type = 'ACCOUNT'
        AND i.deleted = 0
  );

-- ------------------------------------------------------------
-- 5. admin 绑定 PLATFORM_ADMIN（tenant_id = NULL）
-- ------------------------------------------------------------
INSERT INTO sys_user_role (id, user_id, role_id, tenant_id,
                           created_at, created_by, created_by_name,
                           updated_at, updated_by, updated_by_name,
                           version, deleted)
SELECT
    16777216001::BIGINT,
    u.id,
    r.id,
    NULL,
    NOW(), 0, 'system',
    NOW(), 0, 'system',
    0, 0
FROM sys_user u
         JOIN sys_role r
              ON r.code = 'PLATFORM_ADMIN' AND r.tenant_id IS NULL AND r.deleted = 0
WHERE u.account = 'admin'
  AND u.deleted = 0
  AND NOT EXISTS (
      SELECT 1
      FROM sys_user_role ur
      WHERE ur.user_id = u.id
        AND ur.role_id = r.id
        AND ur.tenant_id IS NULL
        AND ur.deleted = 0
  );

-- ------------------------------------------------------------
-- 6. 默认本地存储，文件保存在 panova.plugins.file-storage-local.root-path 指定的目录
-- ------------------------------------------------------------
INSERT INTO sys_file_storage (id, code, name, provider, config, is_default, status, remark)
SELECT 20971520001::BIGINT, 'local-primary', '本地存储', 'local', '{}', 1, 1, '初始化创建的默认存储'
WHERE NOT EXISTS (
    SELECT 1 FROM sys_file_storage s
    WHERE s.code = 'local-primary'
      AND s.deleted = 0
);

-- ------------------------------------------------------------
-- 7. 随版本发布的平台编码规则，名称使用 i18n 键
-- ------------------------------------------------------------
INSERT INTO sys_code_rule (id, rule_code, rule_name, max_length, variables, segments, reset_cycle,
                           sequence_dimensions, date_source, overflow_policy, status, tenant_id)
SELECT seed.id, seed.rule_code, seed.rule_name, seed.max_length, seed.variables, seed.segments, seed.reset_cycle,
       '[]'::jsonb, 'CURRENT_DATE', seed.overflow_policy, 1, NULL
FROM (VALUES
    (25165824001::BIGINT, 'system.announcement', 'code.rule.system.announcement', 64,
     '[{"code": "category", "name": "code.var.category"}]'::jsonb,
     '[{"type": "TEXT", "value": "〔"}, {"type": "DATE", "format": "yyyy"}, {"type": "TEXT", "value": "〕"}, {"type": "SEQUENCE", "length": 1, "start": 1, "step": 1, "padding": false}, {"type": "TEXT", "value": "号"}]'::jsonb,
     'YEAR', 'EXPAND'),
    -- 新建租户未填编码时按此规则发号，例如 TN20260001
    (25165824002, 'system.tenant', 'code.rule.system.tenant', 10,
     '[]'::jsonb,
     '[{"type": "TEXT", "value": "TN"}, {"type": "DATE", "format": "yyyy"}, {"type": "SEQUENCE", "length": 4, "start": 1, "step": 1, "padding": true}]'::jsonb,
     'YEAR', 'REJECT')
) AS seed(id, rule_code, rule_name, max_length, variables, segments, reset_cycle, overflow_policy)
WHERE NOT EXISTS (
    SELECT 1 FROM sys_code_rule r
    WHERE r.rule_code = seed.rule_code
      AND r.tenant_id IS NULL
      AND r.deleted = 0
);

-- ------------------------------------------------------------
-- 8. 消息模板：各场景的预置模板，编码与场景定义声明的一致，名称使用场景名称的 i18n 键
--     场景没有指定默认模板时使用预置模板；预置模板可以修改，不能删除
-- ------------------------------------------------------------
INSERT INTO sys_message_template (id, code, name, locales, default_locale, contents, tenant_id)
SELECT seed.id, seed.code, seed.name, seed.locales, seed.default_locale, seed.contents, NULL
FROM (VALUES
    (29360128001::BIGINT, 'auth.identity-changed', 'message.scene.auth.identity-changed', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"EMAIL":{"zh-CN":{"title":"【{{systemName}}】账号安全提醒：登录{{identityType}}已{{changeType}}","body":"<p>您好&#xff1a;</p>\n<p>账号 <strong>{{account}}</strong> 的登录{{identityType}}已于 {{sentAt}} {{changeType}}&#xff0c;此后该{{identityType}}不能再用于登录。</p>\n<p>本邮件发送至变更前的{{identityType}}&#xff0c;用于提示账号登录方式的变更。如为本人操作&#xff0c;无需处理。</p>\n<p><strong>如非本人操作</strong>&#xff0c;您的账号可能已被他人登录&#xff0c;请立即修改登录密码并联系管理员核实。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Security alert: sign-in {{identityType}} {{changeType}}","body":"<p>Hello,</p>\n<p>The sign-in {{identityType}} of account <strong>{{account}}</strong> was {{changeType}} at {{sentAt}} and can no longer be used to sign in.</p>\n<p>This email is sent to the previous {{identityType}} to inform you of the change. If you made this change, no action is required.</p>\n<p><strong>If you did not make this change</strong>, your account may have been accessed by someone else. Change your password immediately and contact your administrator.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"SMS":{"zh-CN":{"title":null,"body":null,"editorDocument":null,"preview":"账号{{account}}的登录{{identityType}}已{{changeType}}，本号码不能再用于登录。如非本人操作，请立即修改密码并联系管理员。","providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":null,"body":null,"editorDocument":null,"preview":"The sign-in {{identityType}} of account {{account}} was {{changeType}}. This number can no longer be used to sign in. If you did not make this change, change your password immediately.","providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128002::BIGINT, 'auth.password.expiring', 'message.scene.auth.password.expiring', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"登录密码将于 {{expireDate}} 到期","body":"<p>您的登录密码将于 {{expireDate}} 到期&#xff0c;剩余 {{daysRemaining}} 天。请尽快在个人中心修改密码&#xff1b;到期后&#xff0c;登录时须先修改密码方可继续使用。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"Your password expires on {{expireDate}}","body":"<p>Your sign-in password expires on {{expireDate}}, with {{daysRemaining}} day(s) remaining. Please change it in your profile soon. After it expires, you must change it at sign-in before you can continue.</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】登录密码将于 {{expireDate}} 到期","body":"<p>{{receiverName}}&#xff0c;您好&#xff1a;</p>\n<p>您的登录密码将于 <strong>{{expireDate}}</strong> 到期&#xff0c;剩余 {{daysRemaining}} 天。请尽快在个人中心修改密码&#xff1b;到期后&#xff0c;登录时须先修改密码方可继续使用。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Your password expires on {{expireDate}}","body":"<p>Dear {{receiverName}},</p>\n<p>Your sign-in password expires on <strong>{{expireDate}}</strong>, with {{daysRemaining}} day(s) remaining. Please change it in your profile soon. After it expires, you must change it at sign-in before you can continue.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128003::BIGINT, 'auth.verify-code', 'message.scene.auth.verify-code', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"EMAIL":{"zh-CN":{"title":"【{{systemName}}】验证码","body":"<p>您好&#xff1a;</p>\n<p>您正在{{purpose}}&#xff0c;验证码为&#xff1a;</p>\n<p style=\"margin:16px 0;padding:12px 16px;background-color:#f4f5f7;font-size:28px;font-weight:600;letter-spacing:6px\">{{code}}</p>\n<p>验证码 {{ttlMinutes}} 分钟内有效&#xff0c;仅可使用一次&#xff0c;请勿泄露给他人。</p>\n<p style=\"color:#6b7280;font-size:12px\">如非本人操作&#xff0c;请忽略本邮件&#xff0c;您的账号不会受到影响。{{systemName}} 不会以任何理由向您索要验证码。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Your verification code","body":"<p>Hello,</p>\n<p>You are trying to {{purpose}}. Your verification code is:</p>\n<p style=\"margin:16px 0;padding:12px 16px;background-color:#f4f5f7;font-size:28px;font-weight:600;letter-spacing:6px\">{{code}}</p>\n<p>The code is valid for {{ttlMinutes}} minutes and can be used only once. Do not share it with anyone.</p>\n<p style=\"color:#6b7280;font-size:12px\">If you did not request this code, please ignore this email; your account will not be affected. {{systemName}} will never ask you for a verification code.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"SMS":{"zh-CN":{"title":null,"body":null,"editorDocument":null,"preview":"您的验证码为{{code}}，用于{{purpose}}，{{ttlMinutes}}分钟内有效。请勿泄露给他人，如非本人操作请忽略。","providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":null,"body":null,"editorDocument":null,"preview":"Your verification code is {{code}}. Use it to {{purpose}} within {{ttlMinutes}} minutes. Do not share it. If you did not request it, please ignore this message.","providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128004::BIGINT, 'system.announcement.publish', 'message.scene.system.announcement.publish', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"新公告：{{title}}","body":"<p>{{publishDeptName}}发布了公告《{{title}}》&#xff08;编号&#xff1a;{{announcementNo}}&#xff09;。</p><p>{{#summary}}{{summary}}{{/summary}}{{^summary}}请登录系统查看公告全文。{{/summary}}</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"New announcement: {{title}}","body":"<p>{{publishDeptName}} published the announcement &#34;{{title}}&#34; (No. {{announcementNo}}).</p><p>{{#summary}}{{summary}}{{/summary}}{{^summary}}Sign in to read the full announcement.{{/summary}}</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】公告：{{title}}","body":"<p>{{receiverName}}&#xff0c;您好&#xff1a;</p>\n<p>{{publishDeptName}}发布了公告《<strong>{{title}}</strong>》&#xff08;编号&#xff1a;{{announcementNo}}&#xff09;。</p>\n<p>{{#summary}}{{summary}}{{/summary}}{{^summary}}请登录系统查看公告全文。{{/summary}}</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Announcement: {{title}}","body":"<p>Dear {{receiverName}},</p>\n<p>{{publishDeptName}} published the announcement <strong>{{title}}</strong> (No. {{announcementNo}}).</p>\n<p>{{#summary}}{{summary}}{{/summary}}{{^summary}}Sign in to read the full announcement.{{/summary}}</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128005::BIGINT, 'system.announcement.remind', 'message.scene.system.announcement.remind', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"公告待阅：{{title}}","body":"<p>{{publishDeptName}}发布的公告《{{title}}》&#xff08;编号&#xff1a;{{announcementNo}}&#xff09;需要您阅读&#xff0c;请及时查看&#xff1b;如公告要求回执&#xff0c;请在查看后确认。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"Announcement to read: {{title}}","body":"<p>The announcement &#34;{{title}}&#34; (No. {{announcementNo}}) from {{publishDeptName}} requires your attention. Please read it soon, and confirm receipt after reading if required.</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】公告待阅：{{title}}","body":"<p>{{receiverName}}&#xff0c;您好&#xff1a;</p>\n<p>{{publishDeptName}}发布的公告《<strong>{{title}}</strong>》&#xff08;编号&#xff1a;{{announcementNo}}&#xff09;需要您阅读&#xff0c;请及时查看&#xff1b;如公告要求回执&#xff0c;请在查看后确认。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Announcement to read: {{title}}","body":"<p>Dear {{receiverName}},</p>\n<p>The announcement <strong>{{title}}</strong> (No. {{announcementNo}}) from {{publishDeptName}} requires your attention. Please read it soon, and confirm receipt after reading if required.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128006::BIGINT, 'system.exception.alarm', 'message.scene.system.exception.alarm', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"系统异常：{{exceptionClass}}","body":"<p>接口 {{requestPath}} 出现未处理的异常&#xff0c;上次通知以来共 {{occurrenceCount}} 次&#xff0c;最近一次在 {{lastOccurredAt}}。</p><p>位置&#xff1a;{{location}}<br />消息&#xff1a;{{exceptionMessage}}<br />追踪标识&#xff1a;{{traceId}}</p><p>同一问题 30 分钟内只通知一次&#xff0c;期间的次数合并到下一条通知。点击查看日志中心的异常记录。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"System error: {{exceptionClass}}","body":"<p>{{requestPath}} hit an unhandled error {{occurrenceCount}} time(s) since the last alert, most recently at {{lastOccurredAt}}.</p><p>Location: {{location}}<br />Message: {{exceptionMessage}}<br />Trace ID: {{traceId}}</p><p>The same issue is reported at most once every 30 minutes; occurrences in between are added to the next alert. Click to view the records in the log center.</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】系统异常：{{exceptionClass}}","body":"<p>系统出现未处理的异常&#xff0c;请及时排查。</p>\n<ul><li>异常类型&#xff1a;{{exceptionClass}}</li><li>异常消息&#xff1a;{{exceptionMessage}}</li><li>发生位置&#xff1a;{{location}}</li><li>接口&#xff1a;{{requestPath}}</li><li>实例&#xff1a;{{instanceId}}</li><li>发生次数&#xff1a;{{occurrenceCount}}</li><li>首次发生&#xff1a;{{firstOccurredAt}}</li><li>最近发生&#xff1a;{{lastOccurredAt}}</li><li>追踪标识&#xff1a;{{traceId}}</li><li>问题指纹&#xff1a;{{fingerprint}}</li></ul>\n<p>同一问题 30 分钟内只通知一次&#xff0c;期间的次数合并到下一条通知。完整记录与堆栈请到日志中心的异常日志中按问题指纹查看。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] System error: {{exceptionClass}}","body":"<p>An unhandled error occurred. Please look into it.</p>\n<ul><li>Exception: {{exceptionClass}}</li><li>Message: {{exceptionMessage}}</li><li>Location: {{location}}</li><li>Endpoint: {{requestPath}}</li><li>Instance: {{instanceId}}</li><li>Occurrences: {{occurrenceCount}}</li><li>First seen: {{firstOccurredAt}}</li><li>Last seen: {{lastOccurredAt}}</li><li>Trace ID: {{traceId}}</li><li>Fingerprint: {{fingerprint}}</li></ul>\n<p>The same issue is reported at most once every 30 minutes; occurrences in between are added to the next alert. See the exception logs in the log center for full records and stack traces, filtered by fingerprint.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128007::BIGINT, 'system.trace.untrusted', 'message.scene.system.trace.untrusted', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"反向代理密钥校验失败","body":"<p>上次通知以来有 {{occurrenceCount}} 个请求未通过反向代理的密钥校验&#xff0c;最近一次在 {{lastOccurredAt}}&#xff0c;来源地址 {{remoteAddr}}&#xff0c;接口 {{requestPath}}。</p><p>业务处理不受影响&#xff0c;但这些请求的 traceId 由后端重新生成&#xff0c;无法与 Nginx 访问日志对应。请核对 Nginx 与后端配置的 traceId 共享密钥是否一致。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"Reverse proxy secret check failed","body":"<p>{{occurrenceCount}} request(s) failed the reverse proxy secret check since the last alert, most recently at {{lastOccurredAt}} from {{remoteAddr}} on {{requestPath}}.</p><p>Request handling is not affected, but the backend generated new trace IDs for these requests, so they cannot be matched with the Nginx access log. Check that the trace ID shared secret is the same in Nginx and the backend.</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】反向代理密钥校验失败","body":"<p>部分请求未通过反向代理的密钥校验。业务处理不受影响&#xff0c;但这些请求的 traceId 由后端重新生成&#xff0c;无法与 Nginx 访问日志对应&#xff0c;排查问题时不能按同一个 traceId 串联。</p>\n<ul><li>请求数量&#xff1a;{{occurrenceCount}}</li><li>首次发生&#xff1a;{{firstOccurredAt}}</li><li>最近发生&#xff1a;{{lastOccurredAt}}</li><li>最近来源地址&#xff1a;{{remoteAddr}}</li><li>最近请求接口&#xff1a;{{requestPath}}</li><li>处理实例&#xff1a;{{instanceId}}</li></ul>\n<p>排查建议&#xff1a;</p>\n<ol><li>核对 Nginx 配置的 traceId 共享密钥与后端的 PANOVA_TRACE_INBOUND_SECRET 是否一致&#xff0c;常见于只更换了其中一端</li><li>两端一致时&#xff0c;确认后端端口没有对外开放&#xff0c;避免客户端绕过反向代理直接访问并伪造请求头</li></ol>\n<p>30 分钟内只通知一次&#xff0c;期间的请求数量合并到下一条通知。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Reverse proxy secret check failed","body":"<p>Some requests failed the reverse proxy secret check. Request handling is not affected, but the backend generated new trace IDs for these requests, so they cannot be matched with the Nginx access log or traced end to end by a single trace ID.</p>\n<ul><li>Requests: {{occurrenceCount}}</li><li>First seen: {{firstOccurredAt}}</li><li>Last seen: {{lastOccurredAt}}</li><li>Latest source address: {{remoteAddr}}</li><li>Latest endpoint: {{requestPath}}</li><li>Instance: {{instanceId}}</li></ul>\n<p>Suggested checks:</p>\n<ol><li>Check that the trace ID shared secret in Nginx matches the backend PANOVA_TRACE_INBOUND_SECRET. This usually happens when only one side was changed</li><li>If both match, make sure the backend port is not publicly reachable, so clients cannot bypass the reverse proxy and forge the header</li></ol>\n<p>Alerts are sent at most once every 30 minutes; requests in between are added to the next alert.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128008::BIGINT, 'system.monitor.threshold.alarm', 'message.scene.system.monitor.threshold.alarm', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"监控告警：{{instanceId}} {{metricName}}超阈值","body":"<p>实例 <strong>{{instanceId}}</strong> 的 <strong>{{metricName}}</strong> 当前值为 <strong>{{currentValue}}</strong>&#xff0c;已连续 {{breachMinutes}} 个周期达到或超过阈值 {{thresholdValue}}&#xff08;触发时间&#xff1a;{{occurredAt}}&#xff09;。</p><p>请前往系统监控页查看实时趋势与资源水位。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"Monitor alert: {{instanceId}} {{metricName}} exceeded threshold","body":"<p>Instance <strong>{{instanceId}}</strong> metric <strong>{{metricName}}</strong> is at <strong>{{currentValue}}</strong>, exceeding threshold {{thresholdValue}} for {{breachMinutes}} consecutive check(s) (triggered at {{occurredAt}}).</p><p>Open the System Monitor page to inspect trends and resource usage.</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】监控告警：{{instanceId}} {{metricName}}超阈值","body":"<p>系统监控检测到实例指标持续超标&#xff0c;请及时排查。</p>\n<ul><li>实例标识&#xff1a;{{instanceId}}</li><li>监控指标&#xff1a;{{metricName}}</li><li>当前值&#xff1a;{{currentValue}}</li><li>告警阈值&#xff1a;{{thresholdValue}}</li><li>持续周期&#xff1a;{{breachMinutes}}</li><li>触发时间&#xff1a;{{occurredAt}}</li></ul>\n<p>同实例同指标在冷却期内不重复发送告警&#xff0c;指标回落至安全水位后将发送恢复通知。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Monitor alert: {{instanceId}} {{metricName}} exceeded threshold","body":"<p>System monitoring detected a sustained threshold breach. Please investigate.</p>\n<ul><li>Instance: {{instanceId}}</li><li>Metric: {{metricName}}</li><li>Current value: {{currentValue}}</li><li>Threshold: {{thresholdValue}}</li><li>Consecutive checks: {{breachMinutes}}</li><li>Occurred at: {{occurredAt}}</li></ul>\n<p>Duplicate alerts are suppressed during the cooldown window. A recovery notice will be sent once the metric returns to normal.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128009::BIGINT, 'system.monitor.instance.down', 'message.scene.system.monitor.instance.down', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"实例异常告警：{{instanceId}}","body":"<p>实例 <strong>{{instanceId}}</strong> 触发异常告警&#xff1a;{{reason}}&#xff08;触发时间&#xff1a;{{occurredAt}}&#xff09;。</p><p>最后在线时间&#xff1a;{{lastOnlineAt}}<br />组件状态&#xff1a;{{componentStatus}}</p><p>请检查实例进程、网络连接及依赖组件健康状态。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"Instance down alert: {{instanceId}}","body":"<p>Instance <strong>{{instanceId}}</strong> triggered an availability alert: {{reason}} (at {{occurredAt}}).</p><p>Last seen: {{lastOnlineAt}}<br />Components: {{componentStatus}}</p><p>Check the process status, network connectivity, and dependent services.</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】实例异常告警：{{instanceId}}","body":"<p>系统监控检测到后端实例失联或健康检查异常&#xff0c;请立即核查。</p>\n<ul><li>实例标识&#xff1a;{{instanceId}}</li><li>异常原因&#xff1a;{{reason}}</li><li>最后在线时间&#xff1a;{{lastOnlineAt}}</li><li>组件状态&#xff1a;{{componentStatus}}</li><li>触发时间&#xff1a;{{occurredAt}}</li></ul>\n<p>实例恢复上线且健康检查正常后将发送恢复通知。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Instance down alert: {{instanceId}}","body":"<p>System monitoring detected an offline or unhealthy backend instance. Please investigate immediately.</p>\n<ul><li>Instance: {{instanceId}}</li><li>Reason: {{reason}}</li><li>Last seen: {{lastOnlineAt}}</li><li>Components: {{componentStatus}}</li><li>Occurred at: {{occurredAt}}</li></ul>\n<p>A recovery notice will be sent once the instance returns healthy.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128010::BIGINT, 'system.monitor.recovered', 'message.scene.system.monitor.recovered', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"监控告警恢复：{{instanceId}} {{alertTarget}}","body":"<p>实例 <strong>{{instanceId}}</strong> 的 <strong>{{alertTarget}}</strong> 已恢复正常&#xff0c;当前值 <strong>{{currentValue}}</strong>&#xff08;恢复时间&#xff1a;{{recoveredAt}}&#xff09;。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"Monitor alert recovered: {{instanceId}} {{alertTarget}}","body":"<p>Instance <strong>{{instanceId}}</strong> <strong>{{alertTarget}}</strong> has recovered. Current value: <strong>{{currentValue}}</strong> (recovered at {{recoveredAt}}).</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】监控告警恢复：{{instanceId}} {{alertTarget}}","body":"<p>以下监控告警已恢复正常&#xff1a;</p>\n<ul><li>实例标识&#xff1a;{{instanceId}}</li><li>恢复项&#xff1a;{{alertTarget}}</li><li>当前值&#xff1a;{{currentValue}}</li><li>恢复时间&#xff1a;{{recoveredAt}}</li></ul>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Monitor alert recovered: {{instanceId}} {{alertTarget}}","body":"<p>The following monitor alert has recovered:</p>\n<ul><li>Instance: {{instanceId}}</li><li>Recovered item: {{alertTarget}}</li><li>Current value: {{currentValue}}</li><li>Recovered at: {{recoveredAt}}</li></ul>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128011::BIGINT, 'system.tenant.expiring', 'message.scene.system.tenant.expiring', '["zh-CN","en-US"]'::jsonb, 'zh-CN', '{"IN_APP": {"zh-CN": {"title": "租户订阅到期提醒", "body": "<p>{{tenantName}} 的订阅到期日为 {{expireDate}}，可使用至 {{graceUntil}}。</p><p>请联系平台管理员续期。</p>", "editorDocument": null, "preview": null, "providerTemplateCode": null, "signName": null, "paramMapping": {}}, "en-US": {"title": "Tenant subscription expiry", "body": "<p>The subscription for {{tenantName}} expires on {{expireDate}}. Access remains available through {{graceUntil}}.</p><p>Contact the platform administrator to renew.</p>", "editorDocument": null, "preview": null, "providerTemplateCode": null, "signName": null, "paramMapping": {}}}}'::jsonb),
    (29360128012::BIGINT, 'system.tenant.invitation', 'message.scene.system.tenant.invitation', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"{{tenantName}} 邀请您加入","body":"<p>{{inviterName}} 邀请您加入租户 <strong>{{tenantName}}</strong>。请在 {{expireAt}} 前到个人中心处理，过期后邀请自动失效。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"{{tenantName}} invited you to join","body":"<p>{{inviterName}} invited you to join the tenant <strong>{{tenantName}}</strong>. Please respond in your profile before {{expireAt}}; the invitation expires after that.</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】{{tenantName}} 邀请您加入","body":"<p>{{receiverName}}&#xff0c;您好&#xff1a;</p>\n<p>{{inviterName}} 邀请您加入租户 <strong>{{tenantName}}</strong>&#xff0c;请在 {{expireAt}} 前登录系统&#xff0c;在个人中心接受或拒绝邀请&#xff1b;过期后邀请自动失效。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] {{tenantName}} invited you to join","body":"<p>Dear {{receiverName}},</p>\n<p>{{inviterName}} invited you to join the tenant <strong>{{tenantName}}</strong>. Sign in and accept or decline the invitation in your profile before {{expireAt}}; it expires after that.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb),
    (29360128013::BIGINT, 'security.login.unusual', 'message.scene.security.login.unusual', '["zh-CN","en-US"]'::jsonb, 'zh-CN',
     '{"IN_APP":{"zh-CN":{"title":"安全提醒：检测到{{riskType}}","body":"<p>您的账号于 {{loginTime}} 在工作区「{{workspaceName}}」完成登录&#xff0c;系统检测到<strong>{{riskType}}</strong>。</p><ul><li>登录 IP&#xff1a;{{clientIp}}</li><li>归属地&#xff1a;{{clientRegion}}</li><li>登录端&#xff1a;{{loginDevice}}&#xff08;{{deviceSummary}}&#xff09;</li></ul><p>如为本人操作&#xff0c;请忽略本提醒&#xff1b;<strong>如非本人操作</strong>&#xff0c;请立即前往个人中心下线异常设备并修改登录密码。</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"Security alert: {{riskType}} detected","body":"<p>Your account signed in to workspace <strong>{{workspaceName}}</strong> at {{loginTime}} and triggered a <strong>{{riskType}}</strong> alert.</p><ul><li>IP address: {{clientIp}}</li><li>Location: {{clientRegion}}</li><li>Client: {{loginDevice}} ({{deviceSummary}})</li></ul><p>If this was you, no action is needed. <strong>If you do not recognize this sign-in</strong>, revoke the session and change your password in your profile immediately.</p>","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}},"EMAIL":{"zh-CN":{"title":"【{{systemName}}】安全提醒：检测到{{riskType}}","body":"<p>{{receiverName}}&#xff0c;您好&#xff1a;</p>\n<p>您的账号于 <strong>{{loginTime}}</strong> 在工作区「{{workspaceName}}」完成登录&#xff0c;系统检测到<strong>{{riskType}}</strong>。</p>\n<ul><li>登录 IP&#xff1a;{{clientIp}}</li><li>归属地&#xff1a;{{clientRegion}}</li><li>登录端&#xff1a;{{loginDevice}}&#xff08;{{deviceSummary}}&#xff09;</li></ul>\n<p>如为本人操作&#xff0c;请忽略本邮件&#xff1b;<strong>如非本人操作</strong>&#xff0c;请立即登录系统前往个人中心撤销该会话并修改密码。</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}},"en-US":{"title":"[{{systemName}}] Security alert: {{riskType}} detected","body":"<p>Dear {{receiverName}},</p>\n<p>Your account signed in to workspace <strong>{{workspaceName}}</strong> at <strong>{{loginTime}}</strong> and triggered a <strong>{{riskType}}</strong> alert.</p>\n<ul><li>IP address: {{clientIp}}</li><li>Location: {{clientRegion}}</li><li>Client: {{loginDevice}} ({{deviceSummary}})</li></ul>\n<p>If this was you, you can ignore this email. <strong>If you do not recognize this sign-in</strong>, open your profile immediately to revoke the session and change your password.</p>\n","editorDocument":null,"preview":null,"providerTemplateCode":null,"signName":null,"paramMapping":{}}}}'::jsonb)
) AS seed(id, code, name, locales, default_locale, contents)
WHERE NOT EXISTS (
    SELECT 1 FROM sys_message_template t
    WHERE t.code = seed.code
      AND t.tenant_id IS NULL
);

-- ------------------------------------------------------------
-- 9. 字典与字典项：系统运行所需的内置字典和默认的公告栏目，生产新库同样写入
--     绑定枚举的字典与后端 @ContractEnum(dict = true) 的枚举一一对应，值与枚举一致，启动时由 ContractEnumDictSynchronizer 补齐缺少的项；
--     这里只提供初始名称、文案和 extra 中的英文、颜色，管理员之后的调整不受启动同步影响
--     user_gender、menu_group 是内置纯字典，代码不按值分支
--     announcement_section 是公告栏目的默认数据（builtin = 0），管理员可以增减，演示公告引用了这些值
-- ------------------------------------------------------------
INSERT INTO sys_dict (id, name, code, description, builtin, sort, status, tenant_id)
SELECT seed.id, seed.name, seed.code, seed.description, seed.builtin, seed.sort, 1, NULL
FROM (VALUES
    (33554432001::BIGINT, '通用状态', 'common_status', '通用启用禁用状态', 10000, 1),
    (33554432002::BIGINT, '菜单类型', 'menu_type', '目录/菜单/按钮类型枚举', 10010, 1),
    (33554432003::BIGINT, '菜单分组', 'menu_group', '菜单导航分组字典，用于前端顶层导航分组配置', 10020, 1),
    (33554432004::BIGINT, '组织类型', 'org_type', '组织层级类型（集团/子公司/分公司）', 10030, 1),
    (33554432005::BIGINT, '用户性别', 'user_gender', '用户性别枚举', 10040, 1),
    (33554432006::BIGINT, '角色用户来源', 'role_user_source_type', '角色与用户的绑定来源：手动分配或岗位继承', 10050, 1),
    (33554432007::BIGINT, '平台用户范围', 'platform_role_filter', '平台用户列表按是否持有平台业务角色分类，不代表租户归属', 10060, 1),
    (33554432008::BIGINT, '文件来源', 'file_business_source', '文件管理的来源名称，值为 模块:类型 或 模块', 10080, 1),
    (33554432009::BIGINT, '公告栏目', 'announcement_section', '公告内容主题，只用于筛选和显示图标；推荐设置保存在字典项扩展字段，企业可自行增减', 1, 0),
    (33554432010::BIGINT, '公告状态', 'announcement_status', '公告的发布状态', 10090, 1),
    (33554432011::BIGINT, '公告阅读要求', 'announcement_read_requirement', '公告是否要求阅读或回执', 10100, 1),
    (33554432012::BIGINT, '工作区类型', 'workspace_type', '平台后台或租户工作区，登录身份和菜单域共用', 10110, 1),
    (33554432013::BIGINT, '登录标识类型', 'identity_type', '账号、邮箱、手机号和第三方平台', 10120, 1),
    (33554432014::BIGINT, '登录标识状态', 'identity_status', '登录标识的验证和绑定状态', 10130, 1),
    (33554432015::BIGINT, '代登录状态', 'impersonation_status', '平台管理员代登录租户的会话状态', 10140, 1),
    (33554432016::BIGINT, '登录设备', 'login_device', '登录会话的设备类型', 10150, 1),
    (33554432017::BIGINT, '登录会话状态', 'login_session_status', '登录会话是否仍然有效', 10160, 1),
    (33554432018::BIGINT, '会话结束原因', 'login_session_revoke_reason', '登录会话被吊销的原因', 10170, 1),
    (33554432019::BIGINT, '消息渠道', 'message_channel', '站内信、邮件、短信及企业微信、飞书、钉钉', 10180, 1),
    (33554432020::BIGINT, '消息分类', 'message_category', '站内信的分类', 10190, 1),
    (33554432021::BIGINT, '消息紧急程度', 'message_priority', '消息和公告的紧急程度', 10200, 1),
    (33554432022::BIGINT, '消息来源', 'message_source_type', '业务触发、手动发送或公告', 10210, 1),
    (33554432023::BIGINT, '消息发送状态', 'message_status', '一次消息发送的整体状态', 10220, 1),
    (33554432024::BIGINT, '消息投递状态', 'message_delivery_status', '单个接收人、单个渠道的投递状态', 10230, 1),
    (33554432025::BIGINT, '接收人规则方式', 'receiver_rule_mode', '包含或排除', 10240, 1),
    (33554432026::BIGINT, '接收人规则类型', 'receiver_rule_type', '按用户、角色、岗位、组织等选择接收人', 10250, 1),
    (33554432027::BIGINT, '接收人范围', 'receiver_range', '按单据所属组织或部门限定接收人', 10260, 1),
    (33554432028::BIGINT, '设置字段访问级别', 'setting_field_access', '租户能否查看或修改平台设置的字段', 10270, 1),
    (33554432029::BIGINT, '筛选操作符', 'filter_operator', '高级筛选的比较方式', 10280, 1),
    (33554432030::BIGINT, '筛选条件组合', 'filter_expression_logic', '满足全部或任一条件', 10290, 1),
    (33554432031::BIGINT, '筛选选项来源', 'filter_option_type', '筛选下拉的选项来源', 10300, 1),
    (33554432032::BIGINT, '筛选视图类型', 'filter_view_type', '基础筛选或高级筛选', 10310, 1),
    (33554432033::BIGINT, '排序方向', 'table_sort_direction', '升序或降序', 10320, 1),
    (33554432034::BIGINT, '筛选提交位置', 'filter_submit_target', '筛选字段进入筛选表达式还是查询参数', 10330, 1),
    (33554432035::BIGINT, '后台任务状态', 'task_status', '后台任务的执行状态', 10340, 1),
    (33554432036::BIGINT, '租户状态', 'tenant_status', '租户能否登录和写入', 10350, 1),
    (33554432037::BIGINT, '接口日志方向', 'log_api_direction', '入站请求或出站调用', 10660, 1),
    (33554432038::BIGINT, '正文采集状态', 'log_capture_status', '接口日志正文是否完整保存', 10670, 1),
    (33554432039::BIGINT, '数据变更类型', 'log_change_kind', '新增、修改或删除', 10680, 1),
    (33554432040::BIGINT, '异常类型', 'log_exception_type', '异常日志的分类', 10690, 1),
    (33554432041::BIGINT, '登录日志动作', 'log_login_action', '登录、刷新、切换租户、退出等', 10700, 1),
    (33554432042::BIGINT, '操作类型', 'operation_type', '操作日志的动作类型', 10710, 1),
    (33554432043::BIGINT, '日志结果', 'log_result', '接口、操作和登录日志的执行结果', 10720, 1),
    (33554432044::BIGINT, '日志来源', 'log_source', '页面、接口、定时任务、系统或数据库', 10730, 1),
    (33554432045::BIGINT, '文件类型', 'file_type', '文件分类：图片、文档、视频、音频、压缩包和其他', 10750, 1),
    (33554432046::BIGINT, '公告展示方式', 'announcement_display_mode', '公告栏、登录弹窗或顶部横幅', 10760, 1),
    (33554432047::BIGINT, '公告投放租户', 'announcement_target_tenant_mode', '平台公告投放到全部租户或指定租户', 10770, 1),
    (33554432048::BIGINT, '公告投放人员', 'announcement_target_member_type', '租户内的全部成员或租户管理员', 10780, 1),
    (33554432049::BIGINT, '流水重置周期', 'code_reset_cycle', '编码规则的流水号按日、周、月、年重置或不重置', 10790, 1),
    (33554432050::BIGINT, '编码日期来源', 'code_date_source', '日期段取当前日期或业务日期', 10800, 1),
    (33554432051::BIGINT, '流水溢出策略', 'code_overflow_policy', '流水号超出位数时自动扩位或拒绝生成', 10810, 1),
    (33554432052::BIGINT, '编码段类型', 'code_segment_type', '编码规则可用的段类型', 10820, 1),
    (33554432053::BIGINT, '消息变量类型', 'message_variable_type', '消息模板变量的取值类型', 10830, 1),
    (33554432054::BIGINT, '数据权限范围', 'data_scope_type', '角色数据权限可选的范围类型', 10840, 1),
    (33554432055::BIGINT, '租户邀请状态', 'tenant_invitation_status', '租户邀请的处理状态', 10860, 1),
    (33554432056::BIGINT, '租户成员加入来源', 'tenant_member_join_source', '成员加入租户的来源：新建、受邀或平台添加', 10870, 1),
    (33554432057::BIGINT, 'IP 白名单范围', 'ip_allow_scope', 'IP 白名单校验范围：仅登录入口或全部请求', 10880, 1),
    (33554432058::BIGINT, '回收站状态', 'recycle_bin_status', '回收站记录的可恢复、已恢复和已彻底清理状态', 10890, 1),
    (33554432059::BIGINT, '字段权限级别', 'field_permission_level', '角色对业务字段的可编辑、只读与隐藏权限级别', 10900, 1),
    (33554432060::BIGINT, '自定义字段类型', 'custom_field_type', '业务实体可扩展自定义字段支持的数据类型', 10910, 1)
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
    (37748736001::BIGINT, 'common_status', '禁用', '0', NULL, '{"en-US":"Disabled","color":"muted"}', 10, 1),
    (37748736002::BIGINT, 'common_status', '启用', '1', NULL, '{"en-US":"Enabled","color":"success"}', 20, 1),
    (37748736003::BIGINT, 'menu_type', '目录', '0', NULL, '{"en-US":"Directory","color":"info"}', 10, 1),
    (37748736004::BIGINT, 'menu_type', '菜单', '1', NULL, '{"en-US":"Menu","color":"success"}', 20, 1),
    (37748736005::BIGINT, 'menu_type', '按钮', '2', NULL, '{"en-US":"Button","color":"warning"}', 30, 1),
    (37748736006::BIGINT, 'menu_group', '常用功能', 'nav.group.general', NULL, '{"en-US":"General"}', 10, 1),
    (37748736007::BIGINT, 'menu_group', '业务管理', 'nav.group.business', NULL, '{"en-US":"Business"}', 20, 1),
    (37748736008::BIGINT, 'menu_group', '系统运维', 'nav.group.platform', NULL, '{"en-US":"System Operations"}', 30, 1),
    (37748736009::BIGINT, 'menu_group', '开发工具', 'nav.group.dev', NULL, '{"en-US":"Developer Tools"}', 40, 1),
    (37748736010::BIGINT, 'org_type', '集团/母公司', '1', NULL, '{"en-US":"Group / Parent company","color":"info"}', 10, 1),
    (37748736011::BIGINT, 'org_type', '子公司', '2', NULL, '{"en-US":"Subsidiary","color":"success"}', 20, 1),
    (37748736012::BIGINT, 'org_type', '分公司', '3', NULL, '{"en-US":"Branch","color":"warning"}', 30, 1),
    (37748736013::BIGINT, 'user_gender', '未知', '0', NULL, '{"en-US":"Unknown"}', 10, 1),
    (37748736014::BIGINT, 'user_gender', '男', '1', NULL, '{"en-US":"Male"}', 20, 1),
    (37748736015::BIGINT, 'user_gender', '女', '2', NULL, '{"en-US":"Female"}', 30, 1),
    (37748736016::BIGINT, 'role_user_source_type', '手动分配', '1', NULL, '{"en-US":"Manual assignment","color":"info"}', 10, 1),
    (37748736017::BIGINT, 'role_user_source_type', '岗位继承', '2', NULL, '{"en-US":"Inherited from position","color":"warning"}', 20, 1),
    (37748736018::BIGINT, 'platform_role_filter', '平台用户', 'PLATFORM_USER', '持有平台业务角色的用户', '{"en-US":"Platform users","description-en-US":"Users with a platform business role"}', 10, 1),
    (37748736019::BIGINT, 'platform_role_filter', '非平台用户', 'TENANT_USER', '未持有平台业务角色的用户，不限是否已加入租户', '{"en-US":"Non-platform users","description-en-US":"Users without a platform business role, regardless of tenant membership"}', 20, 1),
    (37748736020::BIGINT, 'file_business_source', '后台任务', 'system:task', NULL, '{"en-US":"Background task"}', 20, 1),
    (37748736021::BIGINT, 'file_business_source', '单据模板', 'system:template', NULL, '{"en-US":"Document template"}', 30, 1),
    (37748736022::BIGINT, 'file_business_source', '公告', 'system:announcement', NULL, '{"en-US":"Announcement"}', 40, 1),
    (37748736023::BIGINT, 'file_business_source', '邮件 Logo', 'system:message-email-logo', NULL, '{"en-US":"Email logo"}', 50, 1),
    (37748736024::BIGINT, 'file_business_source', '手写签名', 'system:signature', NULL, '{"en-US":"Handwritten signature"}', 60, 1),
    (37748736025::BIGINT, 'announcement_section', '通知公告', 'notice', NULL, '{"en-US":"Notices","icon":"Megaphone"}', 10, 0),
    (37748736026::BIGINT, 'announcement_section', '规章制度', 'regulation', NULL, '{"en-US":"Regulations","icon":"BookOpen","recommendReadRequirement":"RECEIPT"}', 20, 0),
    (37748736027::BIGINT, 'announcement_section', '人事任免', 'personnel', NULL, '{"en-US":"Personnel","icon":"UserCog","recommendLockReceiver":true}', 30, 0),
    (37748736028::BIGINT, 'announcement_section', '新闻动态', 'news', NULL, '{"en-US":"News","icon":"Newspaper"}', 40, 0),
    (37748736029::BIGINT, 'announcement_section', '系统维护', 'maintenance', NULL, '{"en-US":"Maintenance","icon":"Wrench","recommendUrgency":"IMPORTANT","recommendDisplayModes":"BANNER"}', 50, 0),
    (37748736030::BIGINT, 'announcement_status', '草稿', 'DRAFT', NULL, '{"en-US":"Draft","color":"muted"}', 10, 1),
    (37748736031::BIGINT, 'announcement_status', '预约中', 'SCHEDULED', NULL, '{"en-US":"Scheduled","color":"info"}', 20, 1),
    (37748736032::BIGINT, 'announcement_status', '已发布', 'PUBLISHED', NULL, '{"en-US":"Published","color":"success"}', 30, 1),
    (37748736033::BIGINT, 'announcement_status', '已过期', 'EXPIRED', NULL, '{"en-US":"Expired","color":"muted"}', 40, 1),
    (37748736034::BIGINT, 'announcement_status', '已撤回', 'WITHDRAWN', NULL, '{"en-US":"Withdrawn","color":"destructive"}', 50, 1),
    (37748736035::BIGINT, 'announcement_read_requirement', '无要求', 'NONE', NULL, '{"en-US":"None"}', 10, 1),
    (37748736036::BIGINT, 'announcement_read_requirement', '必读', 'REQUIRED', NULL, '{"en-US":"Must read"}', 20, 1),
    (37748736037::BIGINT, 'announcement_read_requirement', '必读并回执', 'RECEIPT', NULL, '{"en-US":"Must read and confirm"}', 30, 1),
    (37748736038::BIGINT, 'workspace_type', '平台', '1', NULL, '{"en-US":"Platform"}', 10, 1),
    (37748736039::BIGINT, 'workspace_type', '租户', '2', NULL, '{"en-US":"Tenant"}', 20, 1),
    (37748736040::BIGINT, 'workspace_type', '平台和租户', '3', NULL, '{"en-US":"Platform and tenant"}', 30, 1),
    (37748736041::BIGINT, 'identity_type', '账号密码', 'ACCOUNT', NULL, '{"en-US":"Password"}', 10, 1),
    (37748736042::BIGINT, 'identity_type', '邮箱', 'EMAIL', NULL, '{"en-US":"Email"}', 30, 1),
    (37748736043::BIGINT, 'identity_type', '手机号', 'PHONE', NULL, '{"en-US":"Phone number"}', 20, 1),
    (37748736044::BIGINT, 'identity_type', '企业微信', 'WECOM', NULL, '{"en-US":"WeCom"}', 40, 1),
    (37748736045::BIGINT, 'identity_type', '飞书', 'FEISHU', NULL, '{"en-US":"Feishu"}', 50, 1),
    (37748736046::BIGINT, 'identity_type', '钉钉', 'DINGTALK', NULL, '{"en-US":"DingTalk"}', 60, 1),
    (37748736047::BIGINT, 'identity_type', '微信', 'WECHAT', NULL, '{"en-US":"WeChat"}', 70, 1),
    (37748736048::BIGINT, 'identity_status', '已验证', 'VERIFIED', NULL, '{"en-US":"Verified","color":"success"}', 10, 1),
    (37748736049::BIGINT, 'identity_status', '未验证', 'UNVERIFIED', NULL, '{"en-US":"Not verified","color":"warning"}', 20, 1),
    (37748736050::BIGINT, 'identity_status', '未绑定', 'UNBOUND', NULL, '{"en-US":"Not added","color":"muted"}', 30, 1),
    (37748736051::BIGINT, 'impersonation_status', '进行中', '1', NULL, '{"en-US":"In Progress","color":"success"}', 20, 1),
    (37748736052::BIGINT, 'impersonation_status', '已结束', '0', NULL, '{"en-US":"Ended","color":"muted"}', 10, 1),
    (37748736053::BIGINT, 'impersonation_status', '已过期', '2', NULL, '{"en-US":"Expired","color":"warning"}', 30, 1),
    (37748736054::BIGINT, 'impersonation_status', '已强制结束', '3', NULL, '{"en-US":"Force ended","color":"destructive"}', 40, 1),
    (37748736055::BIGINT, 'login_device', '网页端', 'WEB', NULL, '{"en-US":"Web","color":"info"}', 10, 1),
    (37748736056::BIGINT, 'login_device', '移动 App', 'MOBILE_APP', NULL, '{"en-US":"Mobile App","color":"success"}', 20, 1),
    (37748736057::BIGINT, 'login_device', '小程序', 'MINI_PROGRAM', NULL, '{"en-US":"Mini Program","color":"primary"}', 30, 1),
    (37748736058::BIGINT, 'login_device', 'PDA App', 'PDA_APP', NULL, '{"en-US":"PDA App","color":"warning"}', 40, 1),
    (37748736059::BIGINT, 'login_session_status', '已撤销', '0', NULL, '{"en-US":"Revoked","color":"destructive"}', 10, 1),
    (37748736060::BIGINT, 'login_session_status', '活跃', '1', NULL, '{"en-US":"Active","color":"success"}', 20, 1),
    (37748736061::BIGINT, 'login_session_status', '已过期', '2', NULL, '{"en-US":"Expired","color":"muted"}', 30, 1),
    (37748736062::BIGINT, 'login_session_revoke_reason', '用户退出', 'LOGOUT', NULL, '{"en-US":"User logout"}', 10, 1),
    (37748736063::BIGINT, 'login_session_revoke_reason', '强制下线', 'KICKED', NULL, '{"en-US":"Signed out remotely"}', 20, 1),
    (37748736064::BIGINT, 'login_session_revoke_reason', '检测到复用', 'REUSE_DETECTED', NULL, '{"en-US":"Reuse detected"}', 30, 1),
    (37748736065::BIGINT, 'login_session_revoke_reason', '租户被停用', 'TENANT_DISABLED', NULL, '{"en-US":"Tenant disabled"}', 50, 1),
    (37748736066::BIGINT, 'login_session_revoke_reason', '被移出租户', 'TENANT_MEMBER_REMOVED', NULL, '{"en-US":"Removed from tenant"}', 60, 1),
    (37748736067::BIGINT, 'login_session_revoke_reason', '租户内被禁用', 'TENANT_MEMBER_DISABLED', NULL, '{"en-US":"Disabled in tenant"}', 70, 1),
    (37748736068::BIGINT, 'login_session_revoke_reason', '会话被顶替', 'REPLACED', NULL, '{"en-US":"Replaced by new login"}', 40, 1),
    (37748736069::BIGINT, 'message_channel', '站内信', 'IN_APP', NULL, '{"en-US":"In-app"}', 10, 1),
    (37748736070::BIGINT, 'message_channel', '邮件', 'EMAIL', NULL, '{"en-US":"Email"}', 20, 1),
    (37748736071::BIGINT, 'message_channel', '短信', 'SMS', NULL, '{"en-US":"SMS"}', 30, 1),
    (37748736072::BIGINT, 'message_channel', '企业微信', 'WECOM', NULL, '{"en-US":"WeCom"}', 40, 1),
    (37748736073::BIGINT, 'message_channel', '飞书', 'FEISHU', NULL, '{"en-US":"Feishu"}', 50, 1),
    (37748736074::BIGINT, 'message_channel', '钉钉', 'DINGTALK', NULL, '{"en-US":"DingTalk"}', 60, 1),
    (37748736075::BIGINT, 'message_category', '业务通知', 'BUSINESS', NULL, '{"en-US":"Business"}', 10, 1),
    (37748736076::BIGINT, 'message_category', '系统通知', 'SYSTEM', NULL, '{"en-US":"System"}', 20, 1),
    (37748736077::BIGINT, 'message_category', '安全通知', 'SECURITY', NULL, '{"en-US":"Security"}', 30, 1),
    (37748736078::BIGINT, 'message_category', '营销通知', 'MARKETING', NULL, '{"en-US":"Marketing"}', 40, 1),
    (37748736079::BIGINT, 'message_priority', '普通', 'NORMAL', NULL, '{"en-US":"Normal"}', 10, 1),
    (37748736080::BIGINT, 'message_priority', '重要', 'IMPORTANT', NULL, '{"en-US":"Important"}', 20, 1),
    (37748736081::BIGINT, 'message_priority', '紧急', 'URGENT', NULL, '{"en-US":"Urgent"}', 30, 1),
    (37748736082::BIGINT, 'message_source_type', '业务通知', 'BUSINESS', NULL, '{"en-US":"Business"}', 10, 1),
    (37748736083::BIGINT, 'message_source_type', '手动发送', 'MANUAL', NULL, '{"en-US":"Manual"}', 20, 1),
    (37748736084::BIGINT, 'message_source_type', '公告', 'ANNOUNCEMENT', NULL, '{"en-US":"Announcement"}', 30, 1),
    (37748736085::BIGINT, 'message_source_type', '测试发送', 'TEST', NULL, '{"en-US":"Test send","color":"info"}', 40, 1),
    (37748736086::BIGINT, 'message_status', '等待发送时间', 'SCHEDULED', NULL, '{"en-US":"Scheduled","color":"info"}', 10, 1),
    (37748736087::BIGINT, 'message_status', '等待处理', 'PENDING', NULL, '{"en-US":"Pending","color":"muted"}', 20, 1),
    (37748736088::BIGINT, 'message_status', '准备中', 'PREPARING', NULL, '{"en-US":"Preparing","color":"primary"}', 30, 1),
    (37748736089::BIGINT, 'message_status', '处理中', 'PROCESSING', NULL, '{"en-US":"Processing","color":"primary"}', 40, 1),
    (37748736090::BIGINT, 'message_status', '已完成', 'COMPLETED', NULL, '{"en-US":"Completed","color":"success"}', 50, 1),
    (37748736091::BIGINT, 'message_status', '部分失败', 'PARTIAL_FAILED', NULL, '{"en-US":"Partially failed","color":"warning"}', 60, 1),
    (37748736092::BIGINT, 'message_status', '失败', 'FAILED', NULL, '{"en-US":"Failed","color":"destructive"}', 70, 1),
    (37748736093::BIGINT, 'message_status', '已取消', 'CANCELED', NULL, '{"en-US":"Canceled","color":"muted"}', 80, 1),
    (37748736094::BIGINT, 'message_delivery_status', '等待发送', 'PENDING', NULL, '{"en-US":"Pending","color":"muted"}', 10, 1),
    (37748736095::BIGINT, 'message_delivery_status', '发送中', 'SENDING', NULL, '{"en-US":"Sending","color":"primary"}', 20, 1),
    (37748736096::BIGINT, 'message_delivery_status', '成功', 'SUCCEEDED', NULL, '{"en-US":"Succeeded","color":"success"}', 30, 1),
    (37748736097::BIGINT, 'message_delivery_status', '失败', 'FAILED', NULL, '{"en-US":"Failed","color":"destructive"}', 40, 1),
    (37748736098::BIGINT, 'message_delivery_status', '已取消', 'CANCELED', NULL, '{"en-US":"Canceled","color":"muted"}', 50, 1),
    (37748736099::BIGINT, 'message_delivery_status', '未发送', 'SKIPPED', NULL, '{"en-US":"Skipped","color":"muted"}', 60, 1),
    (37748736100::BIGINT, 'receiver_rule_mode', '包含', 'INCLUDE', NULL, '{"en-US":"Include"}', 10, 1),
    (37748736101::BIGINT, 'receiver_rule_mode', '排除', 'EXCLUDE', NULL, '{"en-US":"Exclude"}', 20, 1),
    (37748736102::BIGINT, 'receiver_rule_type', '指定用户', 'USER', '选择具体的成员', '{"en-US":"Specific Users","description-en-US":"Pick specific members"}', 10, 1),
    (37748736103::BIGINT, 'receiver_rule_type', '角色', 'ROLE', '拥有所选角色的成员，可限定在某人或单据所在的组织、部门', '{"en-US":"Role","description-en-US":"Members with the selected roles, optionally limited to the organization or department of a person or the document"}', 20, 1),
    (37748736104::BIGINT, 'receiver_rule_type', '岗位', 'POSITION', '担任所选岗位的成员，可限定范围', '{"en-US":"Position","description-en-US":"Members holding the selected positions, optionally limited by range"}', 30, 1),
    (37748736105::BIGINT, 'receiver_rule_type', '部门', 'DEPT', '所选部门的成员，可包含下级部门', '{"en-US":"Department","description-en-US":"Members of the selected departments, optionally including sub-departments"}', 40, 1),
    (37748736106::BIGINT, 'receiver_rule_type', '组织', 'ORG', '所选组织的成员，可包含下级组织', '{"en-US":"Organization","description-en-US":"Members of the selected organizations, optionally including sub-organizations"}', 50, 1),
    (37748736107::BIGINT, 'receiver_rule_type', '全体成员', 'ALL', '当前工作区的全部在职成员', '{"en-US":"All members","description-en-US":"All active members of this workspace"}', 60, 1),
    (37748736108::BIGINT, 'receiver_rule_type', '业务相关人', 'RELATED', '业务提供的人，如制单人、审核人', '{"en-US":"Related Person","description-en-US":"People provided by the business, such as the creator or approver"}', 70, 1),
    (37748736109::BIGINT, 'receiver_rule_type', '部门负责人', 'DEPT_LEADER', '某人所在部门的负责人，可向上找多级', '{"en-US":"Department Head","description-en-US":"Heads of the department a person belongs to, up to several levels"}', 80, 1),
    (37748736110::BIGINT, 'receiver_rule_type', '直属上级', 'DIRECT_LEADER', '某人的直属上级，可向上找多级', '{"en-US":"Direct Manager","description-en-US":"Direct managers of a person, up to several levels"}', 90, 1),
    (37748736111::BIGINT, 'receiver_rule_type', '外部联系人', 'CONTACT', '业务提供的外部联系人，按邮箱或手机号发送', '{"en-US":"External Contact","description-en-US":"External contacts provided by the business, reached by email or phone"}', 100, 1),
    (37748736112::BIGINT, 'receiver_rule_type', '固定外部地址', 'EXTERNAL', '固定的邮箱或手机号', '{"en-US":"Fixed External Address","description-en-US":"Fixed email addresses or phone numbers"}', 110, 1),
    (37748736113::BIGINT, 'receiver_rule_type', '扩展接收人', 'CUSTOM', '业务模块注册的接收人', '{"en-US":"Extended Receiver","description-en-US":"Receivers registered by a business module"}', 120, 1),
    (37748736114::BIGINT, 'receiver_range', '同组织', 'SAME_ORG', NULL, '{"en-US":"Same organization"}', 10, 1),
    (37748736115::BIGINT, 'receiver_range', '同组织及下级', 'SAME_ORG_AND_CHILD', NULL, '{"en-US":"Same organization and below"}', 20, 1),
    (37748736116::BIGINT, 'receiver_range', '同部门', 'SAME_DEPT', NULL, '{"en-US":"Same department"}', 30, 1),
    (37748736117::BIGINT, 'receiver_range', '同部门及下级', 'SAME_DEPT_AND_CHILD', NULL, '{"en-US":"Same department and below"}', 40, 1),
    (37748736118::BIGINT, 'setting_field_access', '平台专属', 'PLATFORM_ONLY', NULL, '{"en-US":"Platform only"}', 10, 1),
    (37748736119::BIGINT, 'setting_field_access', '租户只读', 'TENANT_READ_ONLY', NULL, '{"en-US":"Tenant read-only"}', 20, 1),
    (37748736120::BIGINT, 'setting_field_access', '租户可配置', 'TENANT_EDITABLE', NULL, '{"en-US":"Tenant configurable"}', 30, 1),
    (37748736121::BIGINT, 'filter_operator', '等于', 'EQ', NULL, '{"en-US":"Equals"}', 10, 1),
    (37748736122::BIGINT, 'filter_operator', '不等于', 'NE', NULL, '{"en-US":"Does not equal"}', 20, 1),
    (37748736123::BIGINT, 'filter_operator', '包含', 'CONTAINS', NULL, '{"en-US":"Contains"}', 30, 1),
    (37748736124::BIGINT, 'filter_operator', '不包含', 'NOT_CONTAINS', NULL, '{"en-US":"Does not contain"}', 40, 1),
    (37748736125::BIGINT, 'filter_operator', '开头是', 'STARTS_WITH', NULL, '{"en-US":"Starts with"}', 50, 1),
    (37748736126::BIGINT, 'filter_operator', '结尾是', 'ENDS_WITH', NULL, '{"en-US":"Ends with"}', 60, 1),
    (37748736127::BIGINT, 'filter_operator', '大于', 'GT', NULL, '{"en-US":"Greater than"}', 70, 1),
    (37748736128::BIGINT, 'filter_operator', '大于等于', 'GTE', NULL, '{"en-US":"Greater than or equal to"}', 80, 1),
    (37748736129::BIGINT, 'filter_operator', '小于', 'LT', NULL, '{"en-US":"Less than"}', 90, 1),
    (37748736130::BIGINT, 'filter_operator', '小于等于', 'LTE', NULL, '{"en-US":"Less than or equal to"}', 100, 1),
    (37748736131::BIGINT, 'filter_operator', '介于', 'BETWEEN', NULL, '{"en-US":"Between"}', 110, 1),
    (37748736132::BIGINT, 'filter_operator', '不介于', 'NOT_BETWEEN', NULL, '{"en-US":"Not between"}', 120, 1),
    (37748736133::BIGINT, 'filter_operator', '属于', 'IN', NULL, '{"en-US":"Is any of"}', 130, 1),
    (37748736134::BIGINT, 'filter_operator', '不属于', 'NOT_IN', NULL, '{"en-US":"Is none of"}', 140, 1),
    (37748736135::BIGINT, 'filter_operator', '为空', 'IS_EMPTY', NULL, '{"en-US":"Is empty"}', 150, 1),
    (37748736136::BIGINT, 'filter_operator', '不为空', 'IS_NOT_EMPTY', NULL, '{"en-US":"Is not empty"}', 160, 1),
    (37748736137::BIGINT, 'filter_operator', '未填写', 'IS_NULL', NULL, '{"en-US":"Is unset"}', 170, 1),
    (37748736138::BIGINT, 'filter_operator', '已填写', 'IS_NOT_NULL', NULL, '{"en-US":"Is set"}', 180, 1),
    (37748736139::BIGINT, 'filter_expression_logic', '全部满足', 'AND', NULL, '{"en-US":"Match all"}', 10, 1),
    (37748736140::BIGINT, 'filter_expression_logic', '任一满足', 'OR', NULL, '{"en-US":"Match any"}', 20, 1),
    (37748736141::BIGINT, 'filter_option_type', '直接输入', 'NONE', NULL, '{"en-US":"Direct input"}', 10, 1),
    (37748736142::BIGINT, 'filter_option_type', '数据字典', 'DICT', NULL, '{"en-US":"Data dictionary"}', 20, 1),
    (37748736143::BIGINT, 'filter_option_type', '固定选项', 'FIXED', NULL, '{"en-US":"Fixed options"}', 30, 1),
    (37748736144::BIGINT, 'filter_view_type', '基础筛选', 'BASIC', NULL, '{"en-US":"Basic Filter"}', 10, 1),
    (37748736145::BIGINT, 'filter_view_type', '高级筛选', 'ADVANCED', NULL, '{"en-US":"Advanced Filter"}', 20, 1),
    (37748736146::BIGINT, 'table_sort_direction', '升序', 'ASC', NULL, '{"en-US":"Ascending"}', 10, 1),
    (37748736147::BIGINT, 'table_sort_direction', '降序', 'DESC', NULL, '{"en-US":"Descending"}', 20, 1),
    (37748736148::BIGINT, 'filter_submit_target', '筛选表达式', 'FILTER', NULL, '{"en-US":"Filter expression"}', 10, 1),
    (37748736149::BIGINT, 'filter_submit_target', '查询参数', 'QUERY', NULL, '{"en-US":"Query parameter"}', 20, 1),
    (37748736150::BIGINT, 'task_status', '排队中', 'PENDING', NULL, '{"en-US":"Queued","color":"primary"}', 10, 1),
    (37748736151::BIGINT, 'task_status', '进行中', 'RUNNING', NULL, '{"en-US":"In progress","color":"primary"}', 20, 1),
    (37748736152::BIGINT, 'task_status', '已完成', 'SUCCEEDED', NULL, '{"en-US":"Completed","color":"muted"}', 30, 1),
    (37748736153::BIGINT, 'task_status', '失败', 'FAILED', NULL, '{"en-US":"Failed","color":"destructive"}', 40, 1),
    (37748736154::BIGINT, 'task_status', '已取消', 'CANCELLED', NULL, '{"en-US":"Cancelled","color":"muted"}', 50, 1),
    (37748736155::BIGINT, 'task_status', '已过期', 'EXPIRED', NULL, '{"en-US":"Expired","color":"muted"}', 60, 1),
    (37748736156::BIGINT, 'tenant_status', '启用', '1', NULL, '{"en-US":"Enabled","color":"success"}', 20, 1),
    (37748736157::BIGINT, 'tenant_status', '停用', '0', NULL, '{"en-US":"Disabled","color":"muted"}', 10, 1),
    (37748736158::BIGINT, 'tenant_status', '归档', '2', NULL, '{"en-US":"Archived","color":"warning"}', 30, 1),
    (37748736159::BIGINT, 'log_api_direction', '入站', 'INBOUND', NULL, '{"en-US":"Inbound"}', 10, 1),
    (37748736160::BIGINT, 'log_api_direction', '出站', 'OUTBOUND', NULL, '{"en-US":"Outbound"}', 20, 1),
    (37748736161::BIGINT, 'log_capture_status', '原正文为空', 'EMPTY', NULL, '{"en-US":"Original body was empty"}', 10, 1),
    (37748736162::BIGINT, 'log_capture_status', '未采集', 'SKIPPED', NULL, '{"en-US":"Not captured"}', 20, 1),
    (37748736163::BIGINT, 'log_capture_status', '已截断', 'TRUNCATED', NULL, '{"en-US":"Truncated"}', 30, 1),
    (37748736164::BIGINT, 'log_capture_status', '已保存', 'STORED', NULL, '{"en-US":"Stored"}', 40, 1),
    (37748736165::BIGINT, 'log_capture_status', '未保存', 'OMITTED', NULL, '{"en-US":"Not stored"}', 50, 1),
    (37748736166::BIGINT, 'log_change_kind', '新增', 'INSERT', NULL, '{"en-US":"Insert"}', 10, 1),
    (37748736167::BIGINT, 'log_change_kind', '更新', 'UPDATE', NULL, '{"en-US":"Update"}', 20, 1),
    (37748736168::BIGINT, 'log_change_kind', '删除', 'DELETE', NULL, '{"en-US":"Delete"}', 30, 1),
    (37748736169::BIGINT, 'log_exception_type', '依赖', 'DEPENDENCY', NULL, '{"en-US":"Dependency"}', 10, 1),
    (37748736170::BIGINT, 'log_exception_type', '缺陷', 'BUG', NULL, '{"en-US":"Bug"}', 20, 1),
    (37748736171::BIGINT, 'log_exception_type', '未预期', 'UNEXPECTED', NULL, '{"en-US":"Unexpected"}', 30, 1),
    (37748736172::BIGINT, 'log_exception_type', '认证', 'AUTHENTICATION', NULL, '{"en-US":"Authentication"}', 40, 1),
    (37748736173::BIGINT, 'log_exception_type', '授权', 'AUTHORIZATION', NULL, '{"en-US":"Authorization"}', 50, 1),
    (37748736174::BIGINT, 'log_exception_type', '业务', 'BUSINESS', NULL, '{"en-US":"Business"}', 60, 1),
    (37748736175::BIGINT, 'log_exception_type', '校验', 'VALIDATION', NULL, '{"en-US":"Validation"}', 70, 1),
    (37748736176::BIGINT, 'log_login_action', '登录', 'LOGIN', NULL, '{"en-US":"Sign in"}', 10, 1),
    (37748736177::BIGINT, 'log_login_action', '刷新', 'REFRESH', NULL, '{"en-US":"Refresh"}', 20, 1),
    (37748736178::BIGINT, 'log_login_action', '切换租户', 'SWITCH_TENANT', NULL, '{"en-US":"Switch tenant"}', 30, 1),
    (37748736179::BIGINT, 'log_login_action', '退出', 'LOGOUT', NULL, '{"en-US":"Sign out"}', 40, 1),
    (37748736180::BIGINT, 'log_login_action', '撤销', 'REVOKE', NULL, '{"en-US":"Revoke"}', 50, 1),
    (37748736181::BIGINT, 'log_login_action', '过期', 'EXPIRE', NULL, '{"en-US":"Expire"}', 60, 1),
    (37748736182::BIGINT, 'log_login_action', '令牌复用', 'TOKEN_REUSE', NULL, '{"en-US":"Token reuse"}', 70, 1),
    (37748736183::BIGINT, 'log_login_action', '开始代入', 'IMPERSONATE_START', NULL, '{"en-US":"Start impersonation"}', 80, 1),
    (37748736184::BIGINT, 'log_login_action', '结束代入', 'IMPERSONATE_END', NULL, '{"en-US":"End impersonation"}', 90, 1),
    (37748736185::BIGINT, 'operation_type', '创建', 'CREATE', NULL, '{"en-US":"Created"}', 10, 1),
    (37748736186::BIGINT, 'operation_type', '修改', 'UPDATE', NULL, '{"en-US":"Updated"}', 20, 1),
    (37748736187::BIGINT, 'operation_type', '删除', 'DELETE', NULL, '{"en-US":"Deleted"}', 30, 1),
    (37748736188::BIGINT, 'operation_type', '执行', 'EXECUTE', NULL, '{"en-US":"Executed"}', 40, 1),
    (37748736189::BIGINT, 'operation_type', '导出', 'EXPORT', NULL, '{"en-US":"Exported"}', 50, 1),
    (37748736190::BIGINT, 'operation_type', '上传附件', 'FILE_UPLOAD', NULL, '{"en-US":"Attachment uploaded"}', 60, 1),
    (37748736191::BIGINT, 'operation_type', '删除附件', 'FILE_REMOVE', NULL, '{"en-US":"Attachment removed"}', 70, 1),
    (37748736192::BIGINT, 'log_result', '成功', 'SUCCESS', NULL, '{"en-US":"Success","color":"success","icon":"CircleCheck"}', 10, 1),
    (37748736193::BIGINT, 'log_result', '拒绝', 'REJECTED', NULL, '{"en-US":"Rejected","color":"destructive","icon":"ShieldX"}', 20, 1),
    (37748736194::BIGINT, 'log_result', '失败', 'FAILURE', NULL, '{"en-US":"Failure","color":"destructive","icon":"CircleX"}', 30, 1),
    (37748736195::BIGINT, 'log_result', '未知', 'UNKNOWN', NULL, '{"en-US":"Unknown","color":"muted","icon":"CircleQuestionMark"}', 40, 1),
    (37748736196::BIGINT, 'log_result', '取消', 'CANCELLED', NULL, '{"en-US":"Cancelled","color":"warning","icon":"CircleMinus"}', 50, 1),
    (37748736197::BIGINT, 'log_source', '网页', 'WEB', NULL, '{"en-US":"Web"}', 10, 1),
    (37748736198::BIGINT, 'log_source', '接口', 'API', NULL, '{"en-US":"API"}', 20, 1),
    (37748736199::BIGINT, 'log_source', '任务', 'JOB', NULL, '{"en-US":"Job"}', 30, 1),
    (37748736200::BIGINT, 'log_source', '系统', 'SYSTEM', NULL, '{"en-US":"System"}', 40, 1),
    (37748736201::BIGINT, 'log_source', '数据库', 'DATABASE', NULL, '{"en-US":"Database"}', 50, 1),
    (37748736202::BIGINT, 'file_type', '图片', 'image', NULL, '{"en-US":"Images"}', 10, 1),
    (37748736203::BIGINT, 'file_type', '文档', 'document', NULL, '{"en-US":"Documents"}', 20, 1),
    (37748736204::BIGINT, 'file_type', '视频', 'video', NULL, '{"en-US":"Video"}', 30, 1),
    (37748736205::BIGINT, 'file_type', '音频', 'audio', NULL, '{"en-US":"Audio"}', 40, 1),
    (37748736206::BIGINT, 'file_type', '压缩包', 'archive', NULL, '{"en-US":"Archives"}', 50, 1),
    (37748736207::BIGINT, 'file_type', '其他', 'other', NULL, '{"en-US":"Other"}', 60, 1),
    (37748736208::BIGINT, 'announcement_display_mode', '公告栏', 'BOARD', NULL, '{"en-US":"Board"}', 10, 1),
    (37748736209::BIGINT, 'announcement_display_mode', '登录弹窗', 'POPUP', NULL, '{"en-US":"Sign-in popup"}', 20, 1),
    (37748736210::BIGINT, 'announcement_display_mode', '顶部横幅', 'BANNER', NULL, '{"en-US":"Top banner"}', 30, 1),
    (37748736211::BIGINT, 'announcement_target_tenant_mode', '全部租户', 'ALL', NULL, '{"en-US":"All tenants"}', 10, 1),
    (37748736212::BIGINT, 'announcement_target_tenant_mode', '指定租户', 'SPECIFIED', NULL, '{"en-US":"Selected tenants"}', 20, 1),
    (37748736213::BIGINT, 'announcement_target_member_type', '全部成员', 'ALL_MEMBERS', NULL, '{"en-US":"All members"}', 10, 1),
    (37748736214::BIGINT, 'announcement_target_member_type', '租户管理员', 'TENANT_ADMINS', NULL, '{"en-US":"Tenant administrators"}', 20, 1),
    (37748736215::BIGINT, 'code_reset_cycle', '不重置', 'NONE', NULL, '{"en-US":"No reset"}', 10, 1),
    (37748736216::BIGINT, 'code_reset_cycle', '按日重置', 'DAY', NULL, '{"en-US":"Reset daily"}', 20, 1),
    (37748736217::BIGINT, 'code_reset_cycle', '按周重置', 'WEEK', NULL, '{"en-US":"Reset weekly"}', 30, 1),
    (37748736218::BIGINT, 'code_reset_cycle', '按月重置', 'MONTH', NULL, '{"en-US":"Reset monthly"}', 40, 1),
    (37748736219::BIGINT, 'code_reset_cycle', '按年重置', 'YEAR', NULL, '{"en-US":"Reset yearly"}', 50, 1),
    (37748736220::BIGINT, 'code_date_source', '当前日期', 'CURRENT_DATE', NULL, '{"en-US":"Date of creation"}', 10, 1),
    (37748736221::BIGINT, 'code_date_source', '业务日期', 'BUSINESS_DATE', NULL, '{"en-US":"Document date"}', 20, 1),
    (37748736222::BIGINT, 'code_overflow_policy', '自动扩位', 'EXPAND', NULL, '{"en-US":"Add digits and continue"}', 10, 1),
    (37748736223::BIGINT, 'code_overflow_policy', '拒绝生成', 'REJECT', NULL, '{"en-US":"Stop generating"}', 20, 1),
    (37748736224::BIGINT, 'code_segment_type', '固定文本', 'TEXT', '固定的前缀、后缀或分隔符，如 SO、-', '{"en-US":"Fixed text","description-en-US":"A fixed prefix, suffix or separator, such as SO or -"}', 10, 1),
    (37748736225::BIGINT, 'code_segment_type', '日期', 'DATE', '按指定格式输出日期', '{"en-US":"Date","description-en-US":"Output the date in the selected format"}', 20, 1),
    (37748736226::BIGINT, 'code_segment_type', '流水号', 'SEQUENCE', '按起始值和步长递增，如 0001', '{"en-US":"Sequence","description-en-US":"Increment from the start value, such as 0001"}', 30, 1),
    (37748736227::BIGINT, 'code_segment_type', '变量取值', 'VARIABLE', '直接使用变量内容，可截取指定长度', '{"en-US":"Variable value","description-en-US":"Use a variable directly, with optional truncation"}', 40, 1),
    (37748736228::BIGINT, 'code_segment_type', '变量映射', 'MAPPING', '按映射表转换变量，如 STANDARD → SO', '{"en-US":"Variable mapping","description-en-US":"Convert a variable, such as STANDARD → SO"}', 50, 1),
    (37748736229::BIGINT, 'message_variable_type', '文本', 'STRING', NULL, '{"en-US":"Text"}', 10, 1),
    (37748736230::BIGINT, 'message_variable_type', '数值', 'NUMBER', NULL, '{"en-US":"Number"}', 20, 1),
    (37748736231::BIGINT, 'message_variable_type', '金额', 'MONEY', NULL, '{"en-US":"Amount"}', 30, 1),
    (37748736232::BIGINT, 'message_variable_type', '日期', 'DATE', NULL, '{"en-US":"Date"}', 40, 1),
    (37748736233::BIGINT, 'message_variable_type', '时间', 'DATETIME', NULL, '{"en-US":"Time"}', 50, 1),
    (37748736234::BIGINT, 'message_variable_type', '是或否', 'BOOLEAN', NULL, '{"en-US":"Yes/No"}', 60, 1),
    (37748736235::BIGINT, 'message_variable_type', '枚举', 'ENUM', NULL, '{"en-US":"Option"}', 70, 1),
    (37748736236::BIGINT, 'message_variable_type', '表格', 'TABLE', NULL, '{"en-US":"Table"}', 80, 1),
    (37748736237::BIGINT, 'data_scope_type', '无数据权限', 'NONE', '不允许查看该菜单下的数据', '{"en-US":"No data access","description-en-US":"No access to data under this menu"}', 10, 1),
    (37748736238::BIGINT, 'data_scope_type', '全部数据', 'ALL', '当前租户内的全部数据', '{"en-US":"All data","description-en-US":"All data in the current tenant"}', 20, 1),
    (37748736239::BIGINT, 'data_scope_type', '本组织', 'ORG', '当前用户所属的全部组织', '{"en-US":"Own organization","description-en-US":"All organizations the current user belongs to"}', 30, 1),
    (37748736240::BIGINT, 'data_scope_type', '本组织及下级', 'ORG_AND_CHILD', '所属组织及其所有下级组织', '{"en-US":"Organization and below","description-en-US":"Organizations the user belongs to and all their child organizations"}', 40, 1),
    (37748736241::BIGINT, 'data_scope_type', '仅下级组织', 'CHILD_ORG', '所属组织的下级组织，不含所属组织本身', '{"en-US":"Subordinate orgs only","description-en-US":"Child organizations of the user''s organizations, excluding the user''s own organizations"}', 50, 1),
    (37748736242::BIGINT, 'data_scope_type', '本部门', 'DEPT', '当前用户所属的全部部门', '{"en-US":"Own department","description-en-US":"All departments the current user belongs to"}', 60, 1),
    (37748736243::BIGINT, 'data_scope_type', '本部门及下级', 'DEPT_AND_CHILD', '所属部门及其所有下级部门', '{"en-US":"Department and below","description-en-US":"Departments the user belongs to and all their child departments"}', 70, 1),
    (37748736244::BIGINT, 'data_scope_type', '负责部门及下级', 'MANAGED_DEPT_AND_CHILD', '当前用户负责的部门及所有下级部门', '{"en-US":"Managed departments and below","description-en-US":"Departments the user manages, including all children"}', 80, 1),
    (37748736245::BIGINT, 'data_scope_type', '仅本人', 'SELF', '仅当前用户自己的数据', '{"en-US":"Self only","description-en-US":"Only the current user''s own data"}', 90, 1),
    (37748736246::BIGINT, 'data_scope_type', '本人及下级组织', 'SELF_AND_CHILD_ORG', '当前用户本人的数据，以及所属组织下级组织的数据，不含所属组织本身', '{"en-US":"Self and subordinate orgs","description-en-US":"The current user''s own data, plus child organizations of the user''s organizations, excluding the user''s own organizations"}', 100, 1),
    (37748736247::BIGINT, 'data_scope_type', '指定组织及下级', 'CUSTOM_ORG', '手动选择可查看的组织及其下级', '{"en-US":"Specified organizations and subordinates","description-en-US":"Manually select visible organizations and their subordinates"}', 110, 1),
    (37748736248::BIGINT, 'data_scope_type', '指定部门及下级', 'CUSTOM_DEPT', '手动选择可查看的部门及其下级', '{"en-US":"Specified departments and subordinates","description-en-US":"Manually select visible departments and their subordinates"}', 120, 1),
    (37748736249::BIGINT, 'data_scope_type', '指定用户', 'CUSTOM_USER', '手动选择可查看的用户数据', '{"en-US":"Specified users","description-en-US":"Manually select visible user data"}', 130, 1),
    (37748736250::BIGINT, 'data_scope_type', '条件筛选', 'CUSTOM_FILTER', '按字段条件限制可见数据', '{"en-US":"Conditional filter","description-en-US":"Limit visible data with field conditions"}', 140, 1),
    (37748736251::BIGINT, 'tenant_invitation_status', '待处理', '0', NULL, '{"en-US":"Pending","color":"info"}', 10, 1),
    (37748736252::BIGINT, 'tenant_invitation_status', '已接受', '1', NULL, '{"en-US":"Accepted","color":"success"}', 20, 1),
    (37748736253::BIGINT, 'tenant_invitation_status', '已拒绝', '2', NULL, '{"en-US":"Rejected","color":"destructive"}', 30, 1),
    (37748736254::BIGINT, 'tenant_invitation_status', '已撤销', '3', NULL, '{"en-US":"Canceled","color":"muted"}', 40, 1),
    (37748736255::BIGINT, 'tenant_invitation_status', '已过期', '4', NULL, '{"en-US":"Expired","color":"muted"}', 50, 1),
    (37748736256::BIGINT, 'tenant_member_join_source', '本租户新建', '0', NULL, '{"en-US":"Created","color":"info"}', 10, 1),
    (37748736257::BIGINT, 'tenant_member_join_source', '受邀加入', '1', NULL, '{"en-US":"Invited","color":"success"}', 20, 1),
    (37748736258::BIGINT, 'tenant_member_join_source', '平台添加', '2', NULL, '{"en-US":"Added by platform","color":"warning"}', 30, 1),
    (37748736259::BIGINT, 'ip_allow_scope', '仅登录入口', 'LOGIN_ONLY', '仅校验登录、发送登录验证码、确认租户与切换租户接口', '{"en-US":"Sign-in only","description-en-US":"Enforce allowlist on sign-in, verification code, tenant selection, and workspace switch","color":"info"}', 10, 1),
    (37748736260::BIGINT, 'ip_allow_scope', '全部请求', 'ALL_REQUESTS', '除登录入口外，同步拦截该工作区内全部已登录业务请求', '{"en-US":"All requests","description-en-US":"Enforce allowlist on all authenticated requests in this workspace","color":"warning"}', 20, 1),
    (37748736261::BIGINT, 'recycle_bin_status', '可恢复', '0', NULL, '{"en-US":"Recyclable","color":"info"}', 10, 1),
    (37748736262::BIGINT, 'recycle_bin_status', '已恢复', '1', NULL, '{"en-US":"Restored","color":"success"}', 20, 1),
    (37748736263::BIGINT, 'recycle_bin_status', '已彻底清理', '2', NULL, '{"en-US":"Purged","color":"muted"}', 30, 1),
    (37748736264::BIGINT, 'field_permission_level', '可编辑', 'EDITABLE', '字段可见且允许修改', '{"en-US":"Editable","description-en-US":"Field is visible and editable","color":"success"}', 10, 1),
    (37748736265::BIGINT, 'field_permission_level', '只读', 'READ_ONLY', '字段可见但不可修改', '{"en-US":"Read only","description-en-US":"Field is visible but cannot be modified","color":"warning"}', 20, 1),
    (37748736266::BIGINT, 'field_permission_level', '隐藏', 'HIDDEN', '接口、列表、表单与导出均隐藏该字段', '{"en-US":"Hidden","description-en-US":"Hidden across API responses, tables, forms, and exports","color":"muted"}', 30, 1),
    (37748736267::BIGINT, 'custom_field_type', '文本', 'TEXT', '单行或多行文本输入', '{"en-US":"Text","description-en-US":"Text input","color":"info"}', 10, 1),
    (37748736268::BIGINT, 'custom_field_type', '整数', 'NUMBER', '整数数值输入', '{"en-US":"Integer","description-en-US":"Whole number input","color":"primary"}', 20, 1),
    (37748736269::BIGINT, 'custom_field_type', '小数', 'DECIMAL', '高精度小数输入', '{"en-US":"Decimal","description-en-US":"Decimal number input","color":"primary"}', 30, 1),
    (37748736270::BIGINT, 'custom_field_type', '日期', 'DATE', '标准日期选择（yyyy-MM-dd）', '{"en-US":"Date","description-en-US":"Calendar date (yyyy-MM-dd)","color":"warning"}', 40, 1),
    (37748736271::BIGINT, 'custom_field_type', '布尔', 'BOOLEAN', '是或否开关', '{"en-US":"Boolean","description-en-US":"True/false switch","color":"success"}', 50, 1),
    (37748736272::BIGINT, 'custom_field_type', '单选', 'SELECT', '从预设静态选项中选择', '{"en-US":"Select","description-en-US":"Single choice from configured options","color":"info"}', 60, 1),
    (37748736273::BIGINT, 'custom_field_type', '字典', 'DICT', '从系统数据字典中选择', '{"en-US":"Dictionary","description-en-US":"Single choice from a system dictionary","color":"info"}', 70, 1)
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
-- 10. 核心菜单：目录、页面与按钮权限，可选模块的菜单由各模块迁移脚本写入
--     菜单数据只在迁移脚本维护，前端与演示数据不另存；编写约定：
--     · 按菜单树顺序排列，父在前子在后；顶层工作中心 1、系统管理 999，平台分组目录租户中心 700、
--       审批管理 800、日志中心 900，其余目录以 100 递增；同级菜单与按钮以 10 递增，插入时取中间值
--     · type 0 目录、1 页面（填 component，keep_alive 为 1）、2 按钮；顶层目录必须填 group_label（menu_group 字典值），
--       日志目录 route_name 固定为 LogCenter
--     · 权限码只写在按钮上，分页接口的 page 权限同样要登记；可逗号拼接多个，同一父菜单下解析后的权限码不能重复
--     · 按钮名称写“对象-动作”，按“列表 → 详情 → 新增 → 编辑 → 启停 → 专项操作 → 删除 → 依赖”排列，
--       i18n_key 写 menuButton. 加按钮的驼峰名，文案同时补到前端 zh-CN、en-US 语言包
--     · 页面调用其他模块接口但不开放对应菜单时，在本页面下挂“依赖”按钮登记权限码
--     · menu_domains：[1,2] 双端共享页，[1] 平台专属页，[2] 租户页；平台域菜单不能授权给租户角色
--     · 平台管理员按通配权限使用全部启用菜单，无需授权
-- ------------------------------------------------------------
INSERT INTO sys_menu (id, parent_id, name, type, i18n_key, route_name, route_path, component, icon, permission,
                      group_label, menu_domains, plugin_id, keep_alive, visible, sort, status)
SELECT seed.id, seed.parent_id, seed.name, seed.type, seed.i18n_key, seed.route_name, seed.route_path, seed.component,
       seed.icon, seed.permission, seed.group_label, seed.menu_domains, seed.plugin_id, seed.keep_alive, seed.visible,
       seed.sort, seed.status
FROM (VALUES
    -- 工作中心
    (41943040001::BIGINT, 0::BIGINT, '工作中心', 0, 'route.workspace.title', 'Workspace', '/workspace', NULL, 'LayoutDashboard', NULL, 'nav.group.general', '[1,2]', NULL, 0, 1, 1, 1),
    (41943040002, 41943040001, '数据概览', 1, 'route.dashboard', 'Dashboard', '/dashboard', 'dashboard/index', 'Gauge', NULL, NULL, '[1,2]', NULL, 1, 1, 10, 1),
    (41943040003, 41943040001, '套餐与用量', 1, 'tenantPlan.usage', 'SystemTenantUsage', '/system/tenant-usage', 'system/tenant-usage/index', 'Gauge', NULL, NULL, '[2]', NULL, 1, 0, 25, 1),
    (41943040004, 41943040001, '个人中心', 1, 'route.profile', 'Profile', '/profile', 'profile/index', 'UserCog', NULL, NULL, '[1,2]', NULL, 1, 0, 30, 1),
    (41943040005, 41943040004, '个人中心-修改资料', 2, 'menuButton.profileUpdate', NULL, NULL, NULL, NULL, 'sys:user:me:profile', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040006, 41943040004, '个人中心-修改密码', 2, 'menuButton.profilePassword', NULL, NULL, NULL, NULL, 'sys:user:me:password', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040007, 41943040004, '个人中心-设置主组织', 2, 'menuButton.profileOrgPrimary', NULL, NULL, NULL, NULL, 'sys:user:me:org:primary', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040008, 41943040004, '个人中心-设置主岗位', 2, 'menuButton.profilePositionPrimary', NULL, NULL, NULL, NULL, 'sys:user:me:position:primary', NULL, '[1,2]', NULL, 0, 1, 50, 1),
    (41943040009, 41943040004, '个人中心-保存偏好设置', 2, 'menuButton.profilePreferences', NULL, NULL, NULL, NULL, 'sys:user:me:preferences', NULL, '[1,2]', NULL, 0, 1, 60, 1),
    (41943040010, 41943040004, '个人中心-我的消息', 2, 'menuButton.profileMessage', NULL, NULL, NULL, NULL, 'sys:user:me:message', NULL, '[1,2]', NULL, 0, 1, 80, 1),
    (41943040291, 41943040004, '个人中心-我的任务', 2, 'menuButton.profileTask', NULL, NULL, NULL, NULL, 'sys:user:me:task', NULL, '[1,2]', NULL, 0, 1, 85, 1),
    (41943040011, 41943040004, '个人中心-管理登录方式', 2, 'menuButton.profileIdentity', NULL, NULL, NULL, NULL, 'sys:user:me:identity', NULL, '[1,2]', NULL, 0, 1, 90, 1),
    (41943040012, 41943040004, '个人中心-我的签名', 2, 'menuButton.profileSignature', NULL, NULL, NULL, NULL, 'sys:user:me:signature', NULL, '[1,2]', NULL, 0, 1, 100, 1),
    (41943040014, 41943040004, '个人中心-依赖-时区选项', 2, 'menuButton.profileTimeZoneOptions', NULL, NULL, NULL, NULL, 'sys:user:me:time-zone:options', NULL, '[1,2]', NULL, 0, 1, 120, 1),
    (41943040015, 41943040001, '系统设置', 1, 'route.system.setting', 'SystemSetting', '/setting', 'setting/index', 'SlidersHorizontal', NULL, NULL, '[1,2]', NULL, 1, 0, 40, 1),
    (41943040016, 41943040015, '设置项-列表', 2, 'menuButton.settingDefinitionPage', NULL, NULL, NULL, NULL, 'sys:setting-definition:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040017, 41943040015, '设置项-调整租户可改范围', 2, 'menuButton.settingDefinitionUpdate', NULL, NULL, NULL, NULL, 'sys:setting-definition:update', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040018, 41943040015, '全局配置-查看', 2, 'menuButton.settingValueRead', NULL, NULL, NULL, NULL, 'sys:setting-value:read', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040019, 41943040015, '全局配置-保存', 2, 'menuButton.settingValueUpdate', NULL, NULL, NULL, NULL, 'sys:setting-value:update', NULL, '[1]', NULL, 0, 1, 40, 1),
    (41943040020, 41943040015, '租户配置-查看', 2, 'menuButton.tenantSettingRead', NULL, NULL, NULL, NULL, 'sys:tenant-setting:read', NULL, '[2]', NULL, 0, 1, 50, 1),
    (41943040021, 41943040015, '租户配置-保存', 2, 'menuButton.tenantSettingUpdate', NULL, NULL, NULL, NULL, 'sys:tenant-setting:update', NULL, '[2]', NULL, 0, 1, 60, 1),
    (41943040022, 41943040015, '套餐与用量-查看', 2, 'menuButton.tenantUsageMine', NULL, NULL, NULL, NULL, 'sys:tenant-usage:mine', NULL, '[2]', NULL, 0, 1, 65, 1),
    (41943040023, 41943040015, '筛选字段-列表', 2, 'menuButton.settingTableFilterFieldPage', NULL, NULL, NULL, NULL, 'sys:table-filter-field:page', NULL, '[1]', NULL, 0, 1, 70, 1),
    (41943040024, 41943040015, '筛选字段-启用', 2, 'menuButton.settingTableFilterFieldCreate', NULL, NULL, NULL, NULL, 'sys:table-filter-field:create', NULL, '[1]', NULL, 0, 1, 80, 1),
    (41943040025, 41943040015, '筛选字段-编辑', 2, 'menuButton.settingTableFilterFieldUpdate', NULL, NULL, NULL, NULL, 'sys:table-filter-field:update', NULL, '[1]', NULL, 0, 1, 90, 1),
    -- 租户中心
    (41943040026, 0, '租户中心', 0, 'route.tenantCenter.title', 'TenantCenter', '/tenant-center', NULL, 'BuildingComplex', NULL, 'nav.group.platform', '[1]', NULL, 0, 1, 700, 1),
    (41943040027, 41943040026, '租户管理', 1, 'route.tenantCenter.tenant', 'SystemTenant', '/tenant-center/tenant', 'tenant-center/tenant/index', 'BuildingComplex', NULL, NULL, '[1]', NULL, 1, 1, 10, 1),
    (41943040028, 41943040027, '租户-列表', 2, 'menuButton.tenantPage', NULL, NULL, NULL, NULL, 'sys:tenant:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040029, 41943040027, '租户-详情', 2, 'menuButton.tenantDetail', NULL, NULL, NULL, NULL, 'sys:tenant:detail', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040030, 41943040027, '租户-新增', 2, 'menuButton.tenantCreate', NULL, NULL, NULL, NULL, 'sys:tenant:create', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040031, 41943040027, '租户-编辑', 2, 'menuButton.tenantUpdate', NULL, NULL, NULL, NULL, 'sys:tenant:update', NULL, '[1]', NULL, 0, 1, 40, 1),
    (41943040032, 41943040027, '租户-启停', 2, 'menuButton.tenantStatus', NULL, NULL, NULL, NULL, 'sys:tenant:status', NULL, '[1]', NULL, 0, 1, 50, 1),
    (41943040033, 41943040027, '租户-删除', 2, 'menuButton.tenantDelete', NULL, NULL, NULL, NULL, 'sys:tenant:delete', NULL, '[1]', NULL, 0, 1, 60, 1),
    (41943040034, 41943040027, '租户成员-列表', 2, 'menuButton.tenantUserPage', NULL, NULL, NULL, NULL, 'sys:tenant-user:user-page', NULL, '[1]', NULL, 0, 1, 70, 1),
    (41943040035, 41943040027, '租户成员-加入', 2, 'menuButton.tenantUserAdd', NULL, NULL, NULL, NULL, 'sys:tenant-user:add', NULL, '[1]', NULL, 0, 1, 80, 1),
    (41943040036, 41943040027, '租户成员-启停', 2, 'menuButton.tenantUserStatus', NULL, NULL, NULL, NULL, 'sys:tenant-user:status', NULL, '[1]', NULL, 0, 1, 90, 1),
    (41943040037, 41943040027, '租户成员-重置密码', 2, 'menuButton.tenantUserPasswordReset', NULL, NULL, NULL, NULL, 'sys:tenant-user:password:reset', NULL, '[1]', NULL, 0, 1, 100, 1),
    (41943040038, 41943040027, '租户成员-移除', 2, 'menuButton.tenantUserRemove', NULL, NULL, NULL, NULL, 'sys:tenant-user:remove', NULL, '[1]', NULL, 0, 1, 110, 1),
    (41943040039, 41943040027, '租户模块-列表', 2, 'menuButton.tenantMenuPage', NULL, NULL, NULL, NULL, 'sys:tenant-menu:page', NULL, '[1]', NULL, 0, 1, 120, 1),
    (41943040040, 41943040027, '租户模块-开通', 2, 'menuButton.tenantMenuActivate', NULL, NULL, NULL, NULL, 'sys:tenant-menu:activate', NULL, '[1]', NULL, 0, 1, 130, 1),
    (41943040041, 41943040027, '代入-发起', 2, 'menuButton.impersonateStart', NULL, NULL, NULL, NULL, 'platform:impersonate:start', NULL, '[1]', NULL, 0, 1, 140, 1),
    (41943040042, 41943040027, '代入记录-列表', 2, 'menuButton.impersonatePage', NULL, NULL, NULL, NULL, 'platform:impersonate:page', NULL, '[1]', NULL, 0, 1, 150, 1),
    (41943040043, 41943040027, '代入-强制结束', 2, 'menuButton.impersonateRevoke', NULL, NULL, NULL, NULL, 'platform:impersonate:revoke', NULL, '[1]', NULL, 0, 1, 160, 1),
    (41943040044, 41943040026, '套餐管理', 1, 'route.tenantCenter.tenantPlan', 'SystemTenantPlan', '/tenant-center/tenant-plan', 'tenant-center/tenant-plan/index', 'Package', NULL, NULL, '[1]', NULL, 1, 1, 20, 1),
    (41943040045, 41943040044, '套餐-列表', 2, 'menuButton.tenantPlanPage', NULL, NULL, NULL, NULL, 'sys:tenant-plan:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040046, 41943040044, '套餐-详情', 2, 'menuButton.tenantPlanDetail', NULL, NULL, NULL, NULL, 'sys:tenant-plan:detail', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040047, 41943040044, '套餐-新增', 2, 'menuButton.tenantPlanCreate', NULL, NULL, NULL, NULL, 'sys:tenant-plan:create', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040048, 41943040044, '套餐-编辑', 2, 'menuButton.tenantPlanUpdate', NULL, NULL, NULL, NULL, 'sys:tenant-plan:update', NULL, '[1]', NULL, 0, 1, 40, 1),
    (41943040049, 41943040044, '套餐-删除', 2, 'menuButton.tenantPlanDelete', NULL, NULL, NULL, NULL, 'sys:tenant-plan:delete', NULL, '[1]', NULL, 0, 1, 50, 1),
    -- 日志中心
    (41943040050, 0, '日志中心', 0, 'route.log.title', 'LogCenter', '/log', NULL, 'ScrollText', NULL, 'nav.group.platform', '[1,2]', NULL, 0, 1, 900, 1),
    (41943040051, 41943040050, '操作日志', 1, 'route.log.operation', 'LogOperation', '/log/operation', 'log/operation/index', 'MousePointerClick', NULL, NULL, '[1,2]', NULL, 1, 1, 10, 1),
    (41943040052, 41943040051, '操作日志-列表', 2, 'menuButton.logOperationPage', NULL, NULL, NULL, NULL, 'log:operation:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040053, 41943040051, '操作日志-详情', 2, 'menuButton.logOperationDetail', NULL, NULL, NULL, NULL, 'log:operation:detail', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040054, 41943040050, '数据变更', 1, 'route.log.dataChange', 'LogDataChange', '/log/data-change', 'log/data-change/index', 'FileDiff', NULL, NULL, '[1,2]', NULL, 1, 1, 20, 1),
    (41943040055, 41943040054, '数据变更-列表', 2, 'menuButton.logDataChangePage', NULL, NULL, NULL, NULL, 'log:data-change:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040056, 41943040054, '数据变更-详情', 2, 'menuButton.logDataChangeDetail', NULL, NULL, NULL, NULL, 'log:data-change:detail', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040057, 41943040050, '登录日志', 1, 'route.log.login', 'LogLogin', '/log/login', 'log/login/index', 'LogIn', NULL, NULL, '[1,2]', NULL, 1, 1, 30, 1),
    (41943040058, 41943040057, '登录日志-列表', 2, 'menuButton.logLoginPage', NULL, NULL, NULL, NULL, 'log:login:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040059, 41943040050, '接口日志', 1, 'route.log.api', 'LogApi', '/log/api', 'log/api/index', 'ArrowLeftRight', NULL, NULL, '[1]', NULL, 1, 1, 40, 1),
    (41943040060, 41943040059, '接口日志-列表', 2, 'menuButton.logApiPage', NULL, NULL, NULL, NULL, 'log:api:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040061, 41943040059, '接口日志-详情', 2, 'menuButton.logApiDetail', NULL, NULL, NULL, NULL, 'log:api:detail', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040062, 41943040059, '接口日志-查看请求响应正文', 2, 'menuButton.logApiBody', NULL, NULL, NULL, NULL, 'log:api:body', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040063, 41943040050, '异常日志', 1, 'route.log.exception', 'LogException', '/log/exception', 'log/exception/index', 'Bug', NULL, NULL, '[1]', NULL, 1, 1, 50, 1),
    (41943040064, 41943040063, '异常日志-列表', 2, 'menuButton.logExceptionPage', NULL, NULL, NULL, NULL, 'log:exception:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040065, 41943040063, '异常日志-详情', 2, 'menuButton.logExceptionDetail', NULL, NULL, NULL, NULL, 'log:exception:detail', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040066, 41943040063, '异常日志-查看堆栈', 2, 'menuButton.logExceptionStack', NULL, NULL, NULL, NULL, 'log:exception:stack', NULL, '[1]', NULL, 0, 1, 30, 1),
    -- 系统管理
    (41943040067, 0, '系统管理', 0, 'route.system.title', 'System', '/system', NULL, 'Settings2', NULL, 'nav.group.platform', '[1,2]', NULL, 0, 1, 999, 1),
    (41943040068, 41943040067, '组织管理', 1, 'route.system.org', 'SystemOrg', '/system/org', 'system/org/index', 'Network', NULL, NULL, '[2]', NULL, 1, 1, 20, 1),
    (41943040069, 41943040068, '组织-列表', 2, 'menuButton.orgTree', NULL, NULL, NULL, NULL, 'sys:org:tree', NULL, '[2]', NULL, 0, 1, 10, 1),
    (41943040070, 41943040068, '组织-新增', 2, 'menuButton.orgCreate', NULL, NULL, NULL, NULL, 'sys:org:create', NULL, '[2]', NULL, 0, 1, 20, 1),
    (41943040071, 41943040068, '组织-编辑', 2, 'menuButton.orgUpdate', NULL, NULL, NULL, NULL, 'sys:org:detail,sys:org:update', NULL, '[2]', NULL, 0, 1, 30, 1),
    (41943040072, 41943040068, '组织-删除', 2, 'menuButton.orgDelete', NULL, NULL, NULL, NULL, 'sys:org:delete', NULL, '[2]', NULL, 0, 1, 40, 1),
    (41943040073, 41943040068, '部门-列表', 2, 'menuButton.deptTree', NULL, NULL, NULL, NULL, 'sys:dept:tree', NULL, '[2]', NULL, 0, 1, 50, 1),
    (41943040074, 41943040068, '部门-新增', 2, 'menuButton.deptCreate', NULL, NULL, NULL, NULL, 'sys:dept:create', NULL, '[2]', NULL, 0, 1, 60, 1),
    (41943040075, 41943040068, '部门-编辑', 2, 'menuButton.deptUpdate', NULL, NULL, NULL, NULL, 'sys:dept:detail,sys:dept:update', NULL, '[2]', NULL, 0, 1, 70, 1),
    (41943040076, 41943040068, '部门-删除', 2, 'menuButton.deptDelete', NULL, NULL, NULL, NULL, 'sys:dept:delete', NULL, '[2]', NULL, 0, 1, 80, 1),
    (41943040077, 41943040068, '部门岗位-列表', 2, 'menuButton.deptPositionList', NULL, NULL, NULL, NULL, 'sys:dept:position:list', NULL, '[2]', NULL, 0, 1, 90, 1),
    (41943040078, 41943040068, '部门岗位-分配', 2, 'menuButton.deptPositionAssign', NULL, NULL, NULL, NULL, 'sys:dept:position:assign', NULL, '[2]', NULL, 0, 1, 100, 1),
    (41943040079, 41943040067, '岗位管理', 1, 'route.system.position', 'SystemPosition', '/system/position', 'system/position/index', 'Briefcase', NULL, NULL, '[2]', NULL, 1, 1, 30, 1),
    (41943040080, 41943040079, '岗位-列表', 2, 'menuButton.positionPage', NULL, NULL, NULL, NULL, 'sys:position:page', NULL, '[2]', NULL, 0, 1, 10, 1),
    (41943040081, 41943040079, '岗位-新增', 2, 'menuButton.positionCreate', NULL, NULL, NULL, NULL, 'sys:position:create', NULL, '[2]', NULL, 0, 1, 20, 1),
    (41943040082, 41943040079, '岗位-编辑', 2, 'menuButton.positionUpdate', NULL, NULL, NULL, NULL, 'sys:position:detail,sys:position:update', NULL, '[2]', NULL, 0, 1, 30, 1),
    (41943040083, 41943040079, '岗位-删除', 2, 'menuButton.positionDelete', NULL, NULL, NULL, NULL, 'sys:position:delete', NULL, '[2]', NULL, 0, 1, 40, 1),
    (41943040084, 41943040079, '岗位角色-列表', 2, 'menuButton.positionRoleList', NULL, NULL, NULL, NULL, 'sys:position:role:list', NULL, '[2]', NULL, 0, 1, 50, 1),
    (41943040085, 41943040079, '岗位角色-分配', 2, 'menuButton.positionRoleAssign', NULL, NULL, NULL, NULL, 'sys:position:role:assign', NULL, '[2]', NULL, 0, 1, 60, 1),
    (41943040086, 41943040067, '用户管理', 1, 'route.system.user', 'SystemUser', '/system/user', 'system/user/index', 'Users', NULL, NULL, '[1,2]', NULL, 1, 1, 40, 1),
    (41943040087, 41943040086, '用户-列表', 2, 'menuButton.userPage', NULL, NULL, NULL, NULL, 'sys:user:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040088, 41943040086, '用户-新增', 2, 'menuButton.userCreate', NULL, NULL, NULL, NULL, 'sys:user:create', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040089, 41943040086, '用户-邀请账号', 2, 'menuButton.userJoin', NULL, NULL, NULL, NULL, 'sys:user:invite', NULL, '[2]', NULL, 0, 1, 30, 1),
    (41943040090, 41943040086, '用户-编辑', 2, 'menuButton.userUpdate', NULL, NULL, NULL, NULL, 'sys:user:detail,sys:user:update', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040091, 41943040086, '用户-启停', 2, 'menuButton.userStatus', NULL, NULL, NULL, NULL, 'sys:user:status', NULL, '[1,2]', NULL, 0, 1, 50, 1),
    (41943040092, 41943040086, '用户-重置密码', 2, 'menuButton.userPasswordReset', NULL, NULL, NULL, NULL, 'sys:user:password:reset', NULL, '[1,2]', NULL, 0, 1, 60, 1),
    (41943040093, 41943040086, '用户-解除登录方式', 2, 'menuButton.userIdentityUnbind', NULL, NULL, NULL, NULL, 'sys:user:identity:unbind', NULL, '[1,2]', NULL, 0, 1, 70, 1),
    (41943040094, 41943040086, '用户-解除登录锁定', 2, 'menuButton.userLoginUnlock', NULL, NULL, NULL, NULL, 'sys:user:login:unlock', NULL, '[1]', NULL, 0, 1, 75, 1),
    (41943040095, 41943040086, '用户-分配角色', 2, 'menuButton.roleUserAssign', NULL, NULL, NULL, NULL, 'sys:role:user:assign', NULL, '[1,2]', NULL, 0, 1, 80, 1),
    (41943040096, 41943040086, '用户-查看角色与组织岗位', 2, 'menuButton.userContextDetail', NULL, NULL, NULL, NULL, 'sys:user:context:detail', NULL, '[1,2]', NULL, 0, 1, 90, 1),
    (41943040097, 41943040086, '用户-配置角色与组织岗位', 2, 'menuButton.userContextUpdate', NULL, NULL, NULL, NULL, 'sys:user:context:update', NULL, '[1,2]', NULL, 0, 1, 100, 1),
    (41943040098, 41943040086, '用户-查看可分配角色与组织岗位', 2, 'menuButton.userContextOptions', NULL, NULL, NULL, NULL, 'sys:user:context:options', NULL, '[1,2]', NULL, 0, 1, 110, 1),
    (41943040099, 41943040086, '用户-删除', 2, 'menuButton.userDelete', NULL, NULL, NULL, NULL, 'sys:user:delete', NULL, '[1,2]', NULL, 0, 1, 120, 1),
    (41943040100, 41943040086, '用户角色-列表', 2, 'menuButton.userRoleList', NULL, NULL, NULL, NULL, 'sys:user:role:list', NULL, '[1,2]', NULL, 0, 1, 130, 1),
    (41943040101, 41943040086, '用户组织-列表', 2, 'menuButton.userOrgList', NULL, NULL, NULL, NULL, 'sys:user:org:list', NULL, '[1,2]', NULL, 0, 1, 140, 1),
    (41943040102, 41943040086, '用户岗位-列表', 2, 'menuButton.userPositionList', NULL, NULL, NULL, NULL, 'sys:user:position:list', NULL, '[1,2]', NULL, 0, 1, 150, 1),
    (41943040103, 41943040086, '用户-依赖-角色用户列表', 2, 'menuButton.roleUserPage', NULL, NULL, NULL, NULL, 'sys:role:user:page', NULL, '[1,2]', NULL, 0, 1, 160, 1),
    (41943040104, 41943040086, '用户-依赖-组织/部门树', 2, 'menuButton.userRefTrees', NULL, NULL, NULL, NULL, 'sys:org:tree,sys:dept:tree', NULL, '[1,2]', NULL, 0, 1, 170, 1),
    (41943040105, 41943040067, '角色管理', 1, 'route.system.role', 'SystemRole', '/system/role', 'system/role/index', 'Shield', NULL, NULL, '[1,2]', NULL, 1, 1, 50, 1),
    (41943040106, 41943040105, '角色-列表', 2, 'menuButton.rolePage', NULL, NULL, NULL, NULL, 'sys:role:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040107, 41943040105, '角色-新增', 2, 'menuButton.roleCreate', NULL, NULL, NULL, NULL, 'sys:role:create', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040108, 41943040105, '角色-编辑', 2, 'menuButton.roleUpdate', NULL, NULL, NULL, NULL, 'sys:role:detail,sys:role:update', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040109, 41943040105, '角色-启停', 2, 'menuButton.roleStatus', NULL, NULL, NULL, NULL, 'sys:role:status', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040110, 41943040105, '角色-删除', 2, 'menuButton.roleDelete', NULL, NULL, NULL, NULL, 'sys:role:delete', NULL, '[1,2]', NULL, 0, 1, 50, 1),
    (41943040111, 41943040105, '角色菜单-列表', 2, 'menuButton.roleMenuList', NULL, NULL, NULL, NULL, 'sys:role:menu:list', NULL, '[1,2]', NULL, 0, 1, 60, 1),
    (41943040112, 41943040105, '角色菜单-分配', 2, 'menuButton.roleMenuAssign', NULL, NULL, NULL, NULL, 'sys:role:menu:assign', NULL, '[1,2]', NULL, 0, 1, 70, 1),
    (41943040113, 41943040105, '角色数据规则-列表', 2, 'menuButton.roleDataRuleList', NULL, NULL, NULL, NULL, 'sys:role:data-rule:list', NULL, '[1,2]', NULL, 0, 1, 80, 1),
    (41943040114, 41943040105, '角色数据规则-分配', 2, 'menuButton.roleDataRuleAssign', NULL, NULL, NULL, NULL, 'sys:role:data-rule:assign', NULL, '[1,2]', NULL, 0, 1, 90, 1),
    (41943040115, 41943040105, '角色字段规则-列表', 2, 'menuButton.roleFieldRuleList', NULL, NULL, NULL, NULL, 'sys:role:field-rule:list', NULL, '[1,2]', NULL, 0, 1, 95, 1),
    (41943040116, 41943040105, '角色字段规则-保存', 2, 'menuButton.roleFieldRuleSave', NULL, NULL, NULL, NULL, 'sys:role:field-rule:save', NULL, '[1,2]', NULL, 0, 1, 96, 1),
    (41943040117, 41943040105, '角色-依赖-用户列表', 2, 'menuButton.roleRefUsers', NULL, NULL, NULL, NULL, 'sys:user:page,sys:role:user:page', NULL, '[1,2]', NULL, 0, 1, 100, 1),
    (41943040118, 41943040067, '菜单管理', 1, 'route.system.menu', 'SystemMenu', '/system/menu', 'system/menu/index', 'Menu', NULL, NULL, '[1,2]', NULL, 1, 1, 60, 1),
    (41943040119, 41943040118, '菜单-列表', 2, 'menuButton.menuPage', NULL, NULL, NULL, NULL, 'sys:menu:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040120, 41943040118, '菜单-新增', 2, 'menuButton.menuCreate', NULL, NULL, NULL, NULL, 'sys:menu:create', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040121, 41943040118, '菜单-编辑', 2, 'menuButton.menuUpdate', NULL, NULL, NULL, NULL, 'sys:menu:detail,sys:menu:update', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040122, 41943040118, '菜单-启停', 2, 'menuButton.menuStatus', NULL, NULL, NULL, NULL, 'sys:menu:status', NULL, '[1]', NULL, 0, 1, 40, 1),
    (41943040123, 41943040118, '菜单-显示配置', 2, 'menuButton.tenantMenuOverride', NULL, NULL, NULL, NULL, 'sys:tenant-menu:override', NULL, '[2]', NULL, 0, 1, 50, 1),
    (41943040124, 41943040118, '菜单-删除', 2, 'menuButton.menuDelete', NULL, NULL, NULL, NULL, 'sys:menu:delete', NULL, '[1]', NULL, 0, 1, 60, 1),
    (41943040125, 41943040067, '登录会话', 1, 'route.system.loginSession', 'SystemLoginSession', '/system/login-session', 'system/login-session/index', 'MonitorSmartphone', NULL, NULL, '[1]', NULL, 1, 1, 70, 1),
    (41943040126, 41943040125, '登录会话-列表', 2, 'menuButton.loginSessionPage', NULL, NULL, NULL, NULL, 'sys:login-session:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040127, 41943040125, '登录会话-强制下线', 2, 'menuButton.loginSessionRevoke', NULL, NULL, NULL, NULL, 'sys:login-session:revoke', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040128, 41943040067, '字典管理', 1, 'route.system.dict', 'SystemDict', '/system/dict', 'system/dict/index', 'BookOpen', NULL, NULL, '[1,2]', NULL, 1, 1, 80, 1),
    (41943040129, 41943040128, '字典-列表', 2, 'menuButton.dictPage', NULL, NULL, NULL, NULL, 'sys:dict:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040130, 41943040128, '字典-新增', 2, 'menuButton.dictCreate', NULL, NULL, NULL, NULL, 'sys:dict:create', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040131, 41943040128, '字典-编辑', 2, 'menuButton.dictUpdate', NULL, NULL, NULL, NULL, 'sys:dict:detail,sys:dict:update', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040132, 41943040128, '字典-删除', 2, 'menuButton.dictDelete', NULL, NULL, NULL, NULL, 'sys:dict:delete', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040133, 41943040128, '字典项-列表', 2, 'menuButton.dictItemList', NULL, NULL, NULL, NULL, 'sys:dict:item:page,sys:dict:item:list', NULL, '[1,2]', NULL, 0, 1, 50, 1),
    (41943040134, 41943040128, '字典项-新增', 2, 'menuButton.dictItemCreate', NULL, NULL, NULL, NULL, 'sys:dict:item:create', NULL, '[1,2]', NULL, 0, 1, 60, 1),
    (41943040135, 41943040128, '字典项-编辑', 2, 'menuButton.dictItemUpdate', NULL, NULL, NULL, NULL, 'sys:dict:item:detail,sys:dict:item:update', NULL, '[1,2]', NULL, 0, 1, 70, 1),
    (41943040136, 41943040128, '字典项-删除', 2, 'menuButton.dictItemDelete', NULL, NULL, NULL, NULL, 'sys:dict:item:delete', NULL, '[1,2]', NULL, 0, 1, 80, 1),
    (41943040137, 41943040067, '编号规则', 1, 'route.system.codeRule', 'SystemCodeRule', '/system/code-rule', 'system/code-rule/index', 'Hash', NULL, NULL, '[1,2]', NULL, 1, 1, 90, 1),
    (41943040138, 41943040137, '编号规则-列表', 2, 'menuButton.codeRuleList', NULL, NULL, NULL, NULL, 'sys:code-rule:list', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040139, 41943040137, '编号规则-新增', 2, 'menuButton.codeRuleCreate', NULL, NULL, NULL, NULL, 'sys:code-rule:create', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040140, 41943040137, '编号规则-编辑', 2, 'menuButton.codeRuleUpdate', NULL, NULL, NULL, NULL, 'sys:code-rule:update', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040141, 41943040137, '编号规则-调整流水值', 2, 'menuButton.codeRuleSequence', NULL, NULL, NULL, NULL, 'sys:code-rule:sequence', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040142, 41943040137, '编号规则-删除', 2, 'menuButton.codeRuleDelete', NULL, NULL, NULL, NULL, 'sys:code-rule:delete', NULL, '[1,2]', NULL, 0, 1, 50, 1),
    (41943040143, 41943040067, '单据模板', 1, 'route.system.fileTemplate', 'SystemFileTemplate', '/system/file-template', 'system/file-template/index', 'FileDown', NULL, NULL, '[1,2]', NULL, 1, 1, 100, 1),
    (41943040144, 41943040143, '单据模板-列表', 2, 'menuButton.fileTemplateList', NULL, NULL, NULL, NULL, 'sys:file-template:list', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040145, 41943040143, '单据模板-新增', 2, 'menuButton.fileTemplateCreate', NULL, NULL, NULL, NULL, 'sys:file-template:create', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040146, 41943040143, '单据模板-编辑', 2, 'menuButton.fileTemplateUpdate', NULL, NULL, NULL, NULL, 'sys:file-template:update', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040147, 41943040143, '单据模板-删除', 2, 'menuButton.fileTemplateDelete', NULL, NULL, NULL, NULL, 'sys:file-template:delete', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    -- 消息中心
    (41943040148, 41943040067, '消息中心', 0, 'route.system.messageCenter', 'SystemMessageCenter', '/system/message-center', NULL, 'MessageSquare', NULL, NULL, '[1,2]', NULL, 0, 1, 110, 1),
    (41943040149, 41943040148, '公告管理', 1, 'route.system.messageAnnouncement', 'SystemMessageCenterAnnouncement', '/system/message-center/announcement', 'system/message-center/announcement/index', 'Megaphone', NULL, NULL, '[1,2]', NULL, 1, 1, 10, 1),
    (41943040150, 41943040149, '公告-列表', 2, 'menuButton.messageAnnouncementPage', NULL, NULL, NULL, NULL, 'sys:announcement:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040151, 41943040149, '公告-详情', 2, 'menuButton.messageAnnouncementDetail', NULL, NULL, NULL, NULL, 'sys:announcement:detail', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040152, 41943040149, '公告-新增', 2, 'menuButton.messageAnnouncementCreate', NULL, NULL, NULL, NULL, 'sys:announcement:create', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040153, 41943040149, '公告-编辑', 2, 'menuButton.messageAnnouncementUpdate', NULL, NULL, NULL, NULL, 'sys:announcement:update', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040154, 41943040149, '公告-发布', 2, 'menuButton.messageAnnouncementPublish', NULL, NULL, NULL, NULL, 'sys:announcement:publish', NULL, '[1,2]', NULL, 0, 1, 50, 1),
    (41943040155, 41943040149, '公告-撤回', 2, 'menuButton.messageAnnouncementWithdraw', NULL, NULL, NULL, NULL, 'sys:announcement:withdraw', NULL, '[1,2]', NULL, 0, 1, 60, 1),
    (41943040156, 41943040149, '公告-查看阅读情况', 2, 'menuButton.messageAnnouncementStats', NULL, NULL, NULL, NULL, 'sys:announcement:stats', NULL, '[1,2]', NULL, 0, 1, 70, 1),
    (41943040157, 41943040149, '公告-提醒未读', 2, 'menuButton.messageAnnouncementRemind', NULL, NULL, NULL, NULL, 'sys:announcement:remind', NULL, '[1,2]', NULL, 0, 1, 80, 1),
    (41943040158, 41943040149, '公告-导出阅读情况', 2, 'menuButton.messageAnnouncementExport', NULL, NULL, NULL, NULL, 'sys:announcement:export', NULL, '[1,2]', NULL, 0, 1, 90, 1),
    (41943040159, 41943040149, '公告-删除', 2, 'menuButton.messageAnnouncementDelete', NULL, NULL, NULL, NULL, 'sys:announcement:delete', NULL, '[1,2]', NULL, 0, 1, 100, 1),
    (41943040160, 41943040148, '发送记录', 1, 'route.system.messageRecord', 'SystemMessageCenterRecord', '/system/message-center/record', 'system/message-center/record/index', 'Send', NULL, NULL, '[1,2]', NULL, 1, 1, 20, 1),
    (41943040161, 41943040160, '发送记录-列表', 2, 'menuButton.messageRecordPage', NULL, NULL, NULL, NULL, 'sys:message-record:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040162, 41943040160, '发送记录-手动发送', 2, 'menuButton.messageRecordSend', NULL, NULL, NULL, NULL, 'sys:message-record:send', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040163, 41943040160, '发送记录-手动发送到外部地址', 2, 'menuButton.messageRecordSendExternal', NULL, NULL, NULL, NULL, 'sys:message-record:send-external', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040164, 41943040160, '发送记录-重试投递', 2, 'menuButton.messageRecordRetry', NULL, NULL, NULL, NULL, 'sys:message-record:retry', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040165, 41943040160, '发送记录-取消发送', 2, 'menuButton.messageRecordCancel', NULL, NULL, NULL, NULL, 'sys:message-record:cancel', NULL, '[1,2]', NULL, 0, 1, 50, 1),
    (41943040166, 41943040160, '发送记录-查看完整接收地址', 2, 'menuButton.messageRecordViewAddress', NULL, NULL, NULL, NULL, 'sys:message-record:view-address', NULL, '[1,2]', NULL, 0, 1, 60, 1),
    (41943040167, 41943040160, '发送记录-跨租户查询', 2, 'menuButton.messageRecordTenantQuery', NULL, NULL, NULL, NULL, 'sys:message-record:tenant-query', NULL, '[1]', NULL, 0, 1, 90, 1),
    (41943040168, 41943040148, '消息场景', 1, 'route.system.messageScene', 'SystemMessageCenterScene', '/system/message-center/scene', 'system/message-center/scene/index', 'Zap', NULL, NULL, '[1,2]', NULL, 1, 1, 30, 1),
    (41943040169, 41943040168, '消息场景-列表', 2, 'menuButton.messageSceneList', NULL, NULL, NULL, NULL, 'sys:message-scene:list', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040170, 41943040168, '消息场景-编辑', 2, 'menuButton.messageSceneUpdate', NULL, NULL, NULL, NULL, 'sys:message-scene:update', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040171, 41943040168, '消息场景-预览接收人', 2, 'menuButton.messageScenePreview', NULL, NULL, NULL, NULL, 'sys:message-scene:preview', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040172, 41943040168, '消息场景-恢复默认', 2, 'menuButton.messageSceneRestore', NULL, NULL, NULL, NULL, 'sys:message-scene:restore', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040173, 41943040148, '消息模板', 1, 'route.system.messageTemplate', 'SystemMessageCenterTemplate', '/system/message-center/template', 'system/message-center/template/index', 'FileText', NULL, NULL, '[1,2]', NULL, 1, 1, 40, 1),
    (41943040174, 41943040173, '消息模板-列表', 2, 'menuButton.messageTemplateList', NULL, NULL, NULL, NULL, 'sys:message-template:list', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040175, 41943040173, '消息模板-新增', 2, 'menuButton.messageTemplateCreate', NULL, NULL, NULL, NULL, 'sys:message-template:create', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040176, 41943040173, '消息模板-编辑', 2, 'menuButton.messageTemplateUpdate', NULL, NULL, NULL, NULL, 'sys:message-template:update', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040177, 41943040173, '消息模板-预览', 2, 'menuButton.messageTemplatePreview', NULL, NULL, NULL, NULL, 'sys:message-template:preview', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040178, 41943040173, '消息模板-测试发送', 2, 'menuButton.messageTemplateTest', NULL, NULL, NULL, NULL, 'sys:message-template:test', NULL, '[1,2]', NULL, 0, 1, 50, 1),
    (41943040179, 41943040173, '消息模板-删除', 2, 'menuButton.messageTemplateDelete', NULL, NULL, NULL, NULL, 'sys:message-template:delete', NULL, '[1,2]', NULL, 0, 1, 60, 1),
    (41943040180, 41943040148, '渠道配置', 1, 'route.system.messageChannel', 'SystemMessageCenterChannel', '/system/message-center/channel', 'system/message-center/channel/index', 'Plug', NULL, NULL, '[1]', NULL, 1, 1, 50, 1),
    (41943040181, 41943040180, '渠道配置-列表', 2, 'menuButton.messageChannelPage', NULL, NULL, NULL, NULL, 'sys:message-channel:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040182, 41943040180, '渠道配置-详情', 2, 'menuButton.messageChannelDetail', NULL, NULL, NULL, NULL, 'sys:message-channel:detail', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040183, 41943040180, '渠道配置-新增', 2, 'menuButton.messageChannelCreate', NULL, NULL, NULL, NULL, 'sys:message-channel:create', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040184, 41943040180, '渠道配置-编辑', 2, 'menuButton.messageChannelUpdate', NULL, NULL, NULL, NULL, 'sys:message-channel:update', NULL, '[1]', NULL, 0, 1, 40, 1),
    (41943040185, 41943040180, '渠道配置-测试连接', 2, 'menuButton.messageChannelTest', NULL, NULL, NULL, NULL, 'sys:message-channel:test', NULL, '[1]', NULL, 0, 1, 50, 1),
    (41943040186, 41943040180, '渠道配置-删除', 2, 'menuButton.messageChannelDelete', NULL, NULL, NULL, NULL, 'sys:message-channel:delete', NULL, '[1]', NULL, 0, 1, 60, 1),
    -- 文件服务
    (41943040187, 41943040067, '文件服务', 0, 'route.system.fileService', 'SystemFileService', '/system/file-service', NULL, 'FolderOpen', NULL, NULL, '[1,2]', NULL, 0, 1, 120, 1),
    (41943040188, 41943040187, '文件管理', 1, 'file.title', 'SystemFile', '/system/file-service/file', 'system/file-service/file/index', 'Files', NULL, NULL, '[1,2]', NULL, 1, 1, 10, 1),
    (41943040189, 41943040188, '文件-列表', 2, 'menuButton.filePage', NULL, NULL, NULL, NULL, 'sys:file:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040190, 41943040188, '文件-下载', 2, 'menuButton.fileDownload', NULL, NULL, NULL, NULL, 'sys:file:download', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040191, 41943040188, '文件-分享', 2, 'menuButton.fileShare', NULL, NULL, NULL, NULL, 'sys:file:share', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040192, 41943040188, '文件-删除', 2, 'menuButton.fileDelete', NULL, NULL, NULL, NULL, 'sys:file:delete', NULL, '[1,2]', NULL, 0, 1, 40, 1),
    (41943040193, 41943040187, '存储配置', 1, 'fileStorage.title', 'SystemFileStorage', '/system/file-service/storage', 'system/file-service/storage/index', 'HardDrive', NULL, NULL, '[1]', NULL, 1, 1, 20, 1),
    (41943040194, 41943040193, '存储配置-列表', 2, 'menuButton.fileStoragePage', NULL, NULL, NULL, NULL, 'sys:file-storage:page', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040195, 41943040193, '存储配置-详情', 2, 'menuButton.fileStorageDetail', NULL, NULL, NULL, NULL, 'sys:file-storage:detail', NULL, '[1]', NULL, 0, 1, 20, 1),
    (41943040196, 41943040193, '存储配置-新增', 2, 'menuButton.fileStorageCreate', NULL, NULL, NULL, NULL, 'sys:file-storage:create', NULL, '[1]', NULL, 0, 1, 30, 1),
    (41943040197, 41943040193, '存储配置-编辑', 2, 'menuButton.fileStorageUpdate', NULL, NULL, NULL, NULL, 'sys:file-storage:update', NULL, '[1]', NULL, 0, 1, 40, 1),
    (41943040198, 41943040193, '存储配置-测试连接', 2, 'menuButton.fileStorageTest', NULL, NULL, NULL, NULL, 'sys:file-storage:test', NULL, '[1]', NULL, 0, 1, 50, 1),
    (41943040199, 41943040193, '存储配置-删除', 2, 'menuButton.fileStorageDelete', NULL, NULL, NULL, NULL, 'sys:file-storage:delete', NULL, '[1]', NULL, 0, 1, 60, 1),
    (41943040200, 41943040067, '系统监控', 1, 'route.system.monitor', 'SystemMonitor', '/system/monitor', 'system/monitor/index', 'Cpu', NULL, NULL, '[1]', NULL, 1, 1, 140, 1),
    (41943040201, 41943040200, '系统监控-查看', 2, 'menuButton.monitorView', NULL, NULL, NULL, NULL, 'sys:monitor:view', NULL, '[1]', NULL, 0, 1, 10, 1),
    (41943040202, 41943040067, '回收记录', 1, 'route.system.recycleBin', 'SystemRecycleBin', '/system/recycle-bin', 'system/recycle-bin/index', 'Trash', NULL, NULL, '[1,2]', NULL, 1, 1, 150, 1),
    (41943040203, 41943040202, '回收记录-列表', 2, 'menuButton.recycleBinPage', NULL, NULL, NULL, NULL, 'sys:recycle-bin:page', NULL, '[1,2]', NULL, 0, 1, 10, 1),
    (41943040204, 41943040202, '回收记录-恢复', 2, 'menuButton.recycleBinRestore', NULL, NULL, NULL, NULL, 'sys:recycle-bin:restore', NULL, '[1,2]', NULL, 0, 1, 20, 1),
    (41943040205, 41943040202, '回收记录-彻底删除', 2, 'menuButton.recycleBinPurge', NULL, NULL, NULL, NULL, 'sys:recycle-bin:purge', NULL, '[1,2]', NULL, 0, 1, 30, 1),
    (41943040206, 41943040067, '自定义字段', 1, 'route.system.customField', 'SystemCustomField', '/system/custom-field', 'system/custom-field/index', 'SlidersHorizontal', NULL, NULL, '[2]', NULL, 1, 1, 160, 1),
    (41943040207, 41943040206, '自定义字段-列表', 2, 'menuButton.customFieldPage', NULL, NULL, NULL, NULL, 'sys:custom-field:page', NULL, '[2]', NULL, 0, 1, 10, 1),
    (41943040208, 41943040206, '自定义字段-新增', 2, 'menuButton.customFieldCreate', NULL, NULL, NULL, NULL, 'sys:custom-field:create', NULL, '[2]', NULL, 0, 1, 20, 1),
    (41943040209, 41943040206, '自定义字段-编辑', 2, 'menuButton.customFieldUpdate', NULL, NULL, NULL, NULL, 'sys:custom-field:update', NULL, '[2]', NULL, 0, 1, 30, 1),
    (41943040210, 41943040206, '自定义字段-删除', 2, 'menuButton.customFieldDelete', NULL, NULL, NULL, NULL, 'sys:custom-field:delete', NULL, '[2]', NULL, 0, 1, 40, 1),
    (41943040211, 41943040206, '自定义字段-启停', 2, 'menuButton.customFieldStatus', NULL, NULL, NULL, NULL, 'sys:custom-field:status', NULL, '[2]', NULL, 0, 1, 50, 1)
) AS seed(id, parent_id, name, type, i18n_key, route_name, route_path, component, icon, permission,
          group_label, menu_domains, plugin_id, keep_alive, visible, sort, status)
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu m
    WHERE m.id = seed.id
);

-- ------------------------------------------------------------
-- 11. 平台普通用户 COMMON_USER 的基础菜单：数据概览与个人中心
--     创建租户时，其中可用于租户的菜单会授予租户内置的普通用户角色
-- ------------------------------------------------------------
INSERT INTO sys_role_menu (id, role_id, menu_id, tenant_id)
SELECT seed.id, r.id, seed.menu_id, NULL
FROM (VALUES
    (46137344001::BIGINT, 41943040002::BIGINT), -- 数据概览
    (46137344002, 41943040004), -- 个人中心
    (46137344003, 41943040005), -- 个人中心-修改资料
    (46137344004, 41943040006), -- 个人中心-修改密码
    (46137344005, 41943040007), -- 个人中心-设置主组织
    (46137344006, 41943040008), -- 个人中心-设置主岗位
    (46137344007, 41943040009), -- 个人中心-保存偏好设置
    (46137344008, 41943040014), -- 个人中心-依赖-时区选项
    (46137344009, 41943040010), -- 个人中心-我的消息
    (46137344010, 41943040011), -- 个人中心-管理登录方式
    (46137344011, 41943040012), -- 个人中心-我的签名
    (46137344015, 41943040291) -- 个人中心-我的任务
) AS seed(id, menu_id)
JOIN sys_role r ON r.code = 'COMMON_USER' AND r.tenant_id IS NULL AND r.deleted = 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_menu rm
    WHERE rm.role_id = r.id
      AND rm.menu_id = seed.menu_id
      AND rm.tenant_id IS NULL
      AND rm.deleted = 0
);

-- ------------------------------------------------------------
-- 12. 内置租户套餐：menu_ids 只记目录与页面，开通时由后端补齐下属按钮
--     Standard 只含核心菜单；Pro、Enterprise 的审批、开放平台与示例订单菜单由对应模块迁移追加
--     Enterprise 不限额、长期有效，适合单企业自用
-- ------------------------------------------------------------
WITH core_menu(ids) AS (
    VALUES ('[
        41943040001, 41943040002, 41943040003, 41943040004,
        41943040015, 41943040050, 41943040051, 41943040054,
        41943040057, 41943040067, 41943040068, 41943040079,
        41943040086, 41943040105, 41943040118, 41943040128,
        41943040137, 41943040143, 41943040148, 41943040149,
        41943040160, 41943040168, 41943040173, 41943040187,
        41943040188, 41943040202, 41943040206
    ]'::jsonb)
)
INSERT INTO sys_tenant_plan (id, code, name, description, menu_ids, quotas, default_days, grace_days, sort, status)
SELECT seed.id, seed.code, seed.name, seed.description, core_menu.ids, seed.quotas::jsonb,
       seed.default_days, seed.grace_days, seed.sort, 1
FROM (VALUES
    (50331648001::BIGINT, 'standard', 'Standard', '标准套餐',
        '{"member.count":20,"file.storage-bytes":10737418240,"message.sms-monthly":1000,"message.email-monthly":10000}',
        365, 7, 10),
    (50331648002, 'pro', 'Pro', '专业套餐',
        '{"member.count":100,"file.storage-bytes":107374182400,"message.sms-monthly":10000,"message.email-monthly":100000}',
        365, 7, 20),
    (50331648003, 'enterprise', 'Enterprise', '企业套餐，不限额、长期有效，适合单企业自用',
        '{"member.count":-1,"file.storage-bytes":-1,"message.sms-monthly":-1,"message.email-monthly":-1}',
        NULL, 0, 30)
) AS seed(id, code, name, description, quotas, default_days, grace_days, sort)
CROSS JOIN core_menu
WHERE NOT EXISTS (
    SELECT 1 FROM sys_tenant_plan p
    WHERE p.code = seed.code
      AND p.deleted = 0
);
