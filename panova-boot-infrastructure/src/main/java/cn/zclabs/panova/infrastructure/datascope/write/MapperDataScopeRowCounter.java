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

package cn.zclabs.panova.infrastructure.datascope.write;

import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.write.persistence.DataScopeRowCountMapper;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collection;
import java.util.stream.Stream;

/**
 * 通过通用 Mapper 在当前事务内按资源主键计数，查询经过租户和数据范围拦截器
 * 主键列取自实体映射，不追加业务 Mapper 的逻辑删除条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@RequiredArgsConstructor
public class MapperDataScopeRowCounter implements DataScopeRowCounter {

    /**
     * 延迟获取计数 Mapper，避免拦截器装配时提前创建 SqlSessionFactory
     */
    private final ObjectProvider<DataScopeRowCountMapper> rowCountMapper;

    /**
     * 通过计数 Mapper 执行当前会话中缓存的批量语句，在读取回填主键前完成写入
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public void flushStatements() {
        rowCountMapper.getObject().flushStatements();
    }

    /**
     * 从资源实体映射读取主键列，校验标识符后将主键数组交给通用计数 Mapper
     *
     * @param resource 已登记的数据资源，提供表名和实体映射
     * @param ids      本批待复查主键，由调用方去重
     * @return {@code long} 当前权限上下文中命中的记录数
     * @throws IllegalStateException 资源表名或主键列不是合法标识符时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Override
    public long countByIds(DataResourceMetadata resource, Collection<Long> ids) {
        TableInfo tableInfo = TableInfoHelper.getTableInfo(resource.entityType());
        String keyColumn = tableInfo == null ? null : tableInfo.getKeyColumn();
        // 标识符拼入 SQL，只接受资源元数据中的合法名称
        if (isInvalidIdentifier(resource.tableName()) || isInvalidIdentifier(keyColumn)) {
            throw new IllegalStateException("数据资源 %s 的表名或主键列无效".formatted(resource.code()));
        }
        return rowCountMapper.getObject().countByIds(resource.tableName(), keyColumn, ids.toArray(Long[]::new));
    }

    /**
     * 判断未加引号的标识符是否无效，允许以点分隔 schema、表或列名
     *
     * @param name 表名或列名
     * @return {@code boolean} 名称为空或任一段不符合标识符规则时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static boolean isInvalidIdentifier(String name) {
        return StringUtils.isBlank(name)
            || Stream.of(name.split("\\.", -1)).anyMatch(part -> !SqlIdentifiers.PATTERN.matcher(part).matches());
    }
}
