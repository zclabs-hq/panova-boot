/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev). All rights reserved.
 *
 * This file is part of Panova and is licensed under the Panova Source License, Version 1.0.
 * Free for personal, non-commercial study and internal, non-production evaluation only.
 * Commercial use, production deployment, and customer delivery require prior authorization.
 *
 * Provided "AS IS", without warranty of any kind.
 * See the LICENSE file in the repository root for full terms and authorization requests.
 */

package cn.zclabs.panova.infrastructure.persistence.changetracking;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 写入追踪表前设置事务级 app.log_context，表名通过 Mapper 泛型识别
 * 实际事务和同步已开启时，每个事务首次成功设置后复用；无事务时设置随语句结束失效
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Slf4j
@RequiredArgsConstructor
public class ChangeTrackingContextInterceptor implements InnerInterceptor {

    /**
     * 与触发器 {@code current_setting('app.log_context')} 约定一致
     *
     * @since 1.0.0 - 2026-05-04
     */
    public static final String CONTEXT_SETTING = "app.log_context";

    /**
     * 以参数绑定传入配置名称和 JSON，第三参数 true 表示局部事务设置
     *
     * @since 1.0.0 - 2026-05-04
     */
    static final String SET_CONFIG_SQL = "SELECT set_config(?, ?, true)";

    /**
     * 当前事务已成功设置日志上下文的标记，由事务同步回调解绑，避免批量写入时重复设置
     *
     * @since 1.0.0 - 2026-05-04
     */
    static final Object CONTEXT_BOUND_RESOURCE = new Object();

    /**
     * 提供需要捕获数据变更的表及字段定义
     */
    private final ChangeTrackingTableCatalog catalog;

    /**
     * 缓存 Mapper 语句与目标表的对应关系
     */
    private final ConcurrentHashMap<String, String> tableNameByStatementId = new ConcurrentHashMap<>();

    /**
     * 追踪表写操作前，把日志公共信息写入 PostgreSQL 当前事务的配置项（GUC），供触发器读取
     * Java 捕获异常后不抛给业务，但 {@code set_config} 一旦让数据库把事务标为失败，后续 DML 仍会回滚
     *
     * @param executor  执行器
     * @param ms        映射语句
     * @param parameter 参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Override
    public void beforeUpdate(Executor executor, MappedStatement ms, Object parameter) {
        try {
            // 1. 只处理增删改
            SqlCommandType commandType = ms.getSqlCommandType();
            if (commandType != SqlCommandType.INSERT
                && commandType != SqlCommandType.UPDATE
                && commandType != SqlCommandType.DELETE) {
                return;
            }

            // 2. 只为已登记数据变更追踪的表写入日志上下文
            String tableName = tableNameOf(ms);
            if (tableName == null || !catalog.trackedTables().contains(tableName)) {
                return;
            }

            // 3. 当前数据库事务已设置日志上下文时跳过，REQUIRES_NEW 开启的新事务需重新设置
            if (!TransactionSynchronizationManager.isActualTransactionActive()) {
                log.warn("追踪表写入不在事务内，app.log_context 会在 set_config 后立即失效, table={}", tableName);
            } else if (TransactionSynchronizationManager.hasResource(CONTEXT_BOUND_RESOURCE)) {
                return;
            }

            // 4. 序列化后写入当前连接；只有语句成功才登记本事务标记
            String json = contextJson();
            if (json == null) {
                log.error("数据变更日志上下文序列化失败，已跳过 set_config, table={}", tableName);
                return;
            }
            if (writeContext(executor, json)) {
                rememberContextBound();
            }
        } catch (RuntimeException ex) {
            log.error("数据变更日志上下文准备失败，已跳过", ex);
        }
    }

    /**
     * 登记事务上下文已设置的标记，绑定资源随事务挂起、恢复和完成自动处理
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static void rememberContextBound() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
            || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        if (TransactionSynchronizationManager.hasResource(CONTEXT_BOUND_RESOURCE)) {
            return;
        }
        TransactionSynchronizationManager.bindSynchronizedResource(CONTEXT_BOUND_RESOURCE, Boolean.TRUE);
    }

    /**
     * 按 Mapper 命名空间推导实体表名并缓存结果，不识别动态 SQL 的其他写入表
     *
     * @param ms 映射语句
     * @return {@link String} 表名；无法判断时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    String tableNameOf(MappedStatement ms) {
        String statementId = ms.getId();
        if (StringUtils.isBlank(statementId)) {
            return null;
        }
        String cached = tableNameByStatementId.get(statementId);
        if (cached != null) {
            return StringUtils.defaultIfEmpty(cached, null);
        }
        String tableName = tableNameByMapperId(statementId);
        tableNameByStatementId.put(statementId, StringUtils.defaultString(tableName));
        return tableName;
    }

    /**
     * 从当前线程上下文组装触发器读取的 camelCase JSON，请求线程上带客户端 IP
     *
     * @return {@link String} JSON；序列化失败为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    String contextJson() {
        ThreadContext context = ThreadContext.capture();
        LogHeaderDTO header = LogHeaderDTO.capture(context, Instant.now(), IpUtils.getClientIp());
        return JsonUtils.toJson(contextPayload(header, LogHeaderDTO.commonContext(context, LogInstance.ID)));
    }

    /**
     * 触发器读取的上下文对象，键名与 {@code log_data_change_capture()} 约定一致
     *
     * @param header        日志头
     * @param commonContext 公共上下文项
     * @return {@link Map} 键名使用驼峰命名的上下文数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static Map<String, Object> contextPayload(LogHeaderDTO header, Map<String, Object> commonContext) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", header.tenantId());
        payload.put("occurredAt", Objects.toString(header.occurredAt(), null));
        payload.put("traceId", header.traceId());
        payload.put("actorId", header.actorId());
        payload.put("actorName", header.actorName());
        payload.put("source", header.source() == null ? null : header.source().name());
        payload.put("clientIp", header.clientIp());
        payload.put("clientRegion", header.clientRegion());
        payload.put("context", Objects.requireNonNullElse(commonContext, Map.of()));
        return payload;
    }

    /**
     * 通过参数绑定写入事务配置项，异常只记录，成功才返回 {@code true}
     * 失败时不登记标记，事务仍可用时下次追踪写入会重试；数据库已中止事务时仍须回滚
     *
     * @param executor 执行器
     * @param json     上下文 JSON
     * @return {@code boolean} 语句执行成功为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private boolean writeContext(Executor executor, String json) {
        try {
            Connection connection = executor.getTransaction().getConnection();
            try (PreparedStatement statement = connection.prepareStatement(SET_CONFIG_SQL)) {
                statement.setString(1, CONTEXT_SETTING);
                statement.setString(2, json);
                statement.execute();
                return true;
            }
        } catch (SQLException ex) {
            log.error("写入数据变更日志上下文失败，已跳过", ex);
            return false;
        }
    }

    /**
     * 去掉方法名后按 Mapper 泛型取表名
     *
     * @param statementId 映射语句 ID
     * @return {@link String} 表名；无法判断时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static String tableNameByMapperId(String statementId) {
        int lastDot = statementId.lastIndexOf(Chars.DOT);
        if (lastDot <= 0) {
            return null;
        }
        String mapperName = statementId.substring(0, lastDot);
        try {
            Class<?> mapperClass = Class.forName(mapperName);
            // 从 Mapper 泛型获取真实持久化实体；无法识别时不猜测表名
            Class<?> entityClass = entityClassOf(mapperClass);
            if (entityClass == null) {
                return null;
            }
            TableInfo tableInfo = TableInfoHelper.getTableInfo(entityClass);
            if (tableInfo == null) {
                return null;
            }
            return tableInfo.getTableName();
        } catch (ClassNotFoundException ex) {
            return null;
        }
    }

    /**
     * 沿接口继承链寻找 {@link BaseMapper} 兼容类型，按约定将首个可直接识别的 Class 实参作为实体
     * 不解析任意泛型变量替换或通过 SQL 推断实体类型
     *
     * @param mapperClass Mapper 类型
     * @return {@link Class} 实体类；找不到为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static Class<?> entityClassOf(Class<?> mapperClass) {
        Deque<Class<?>> pending = new ArrayDeque<>();
        Set<Class<?>> visited = new HashSet<>();
        pending.add(mapperClass);
        // 遍历继承接口并去重，兼容多层自定义 Mapper 接口
        while (!pending.isEmpty()) {
            Class<?> current = pending.removeFirst();
            if (!visited.add(current)) {
                continue;
            }
            for (Type type : current.getGenericInterfaces()) {
                Class<?> entityClass = entityClassFromType(type);
                if (entityClass != null) {
                    return entityClass;
                }
                if (type instanceof Class<?> iface) {
                    pending.add(iface);
                } else if (type instanceof ParameterizedType parameterized
                    && parameterized.getRawType() instanceof Class<?> raw) {
                    pending.add(raw);
                }
            }
        }
        return null;
    }

    /**
     * 从参数化类型取出 {@link BaseMapper} 的实体实参
     *
     * @param type 接口类型
     * @return {@link Class} 实体类；不是 {@link BaseMapper} 时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static Class<?> entityClassFromType(Type type) {
        if (!(type instanceof ParameterizedType parameterized)
            || !(parameterized.getRawType() instanceof Class<?> raw)
            || !BaseMapper.class.isAssignableFrom(raw)) {
            return null;
        }
        Type argument = parameterized.getActualTypeArguments()[0];
        return argument instanceof Class<?> entityClass ? entityClass : null;
    }
}
