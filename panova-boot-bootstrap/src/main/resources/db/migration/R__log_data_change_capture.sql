-- ============================================================
-- 数据变更捕获函数：log_data_change_diff、log_data_change_capture
-- Repeatable 迁移，Flyway 在全部 V 迁移之后执行；文件内容变化后按 checksum 重新执行
-- 本文件只维护函数体，不在这里 CREATE / DROP TRIGGER
-- 新增或移除触发器写新的 V 迁移；整套捕获下线时，先用 V 迁移 DROP FUNCTION，再删除本文件
-- ============================================================

-- 计算两份行快照的差异，供触发器调用
-- 排除主键与审计列；遮罩列只记录字段名和 masked=true，不保存前后值
-- tenant_id 参与比较：tenant_id 列保存当前归属，changes 记录租户迁移前后的值
-- p_old 为 NULL 表示新增，p_new 为 NULL 表示删除，二者都非空为更新
CREATE OR REPLACE FUNCTION log_data_change_diff(p_old jsonb, p_new jsonb, p_masked text[])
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

CREATE OR REPLACE FUNCTION log_data_change_capture() RETURNS trigger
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
