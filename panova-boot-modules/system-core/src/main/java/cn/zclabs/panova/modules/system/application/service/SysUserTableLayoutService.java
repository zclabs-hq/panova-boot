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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserTableLayoutResetDTO;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserTableLayoutSaveDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableLayoutVO;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableLayoutRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableLayoutRepository.StoredTableLayout;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 当前工作区单表列布局应用服务
 * <p>
 * 按 {@code (userId, tenantId, tableKey)} 隔离存取，平台工作区 {@code tenantId} 为 {@code null}；
 * 列布局独立于登录上下文下发，保存与重置不清理用户上下文缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-28
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysUserTableLayoutService {

    /**
     * 单表列布局 JSON 的最大字符数，防止提交过大的配置
     */
    private static final int MAX_LAYOUT_JSON_LENGTH = 64 * 1024;

    private final SysUserTableLayoutRepository sysUserTableLayoutRepository;

    /**
     * 读取当前用户在当前工作区下指定表格的列布局
     * <p>
     * 从未保存返回 {@code null}；已重置或布局 JSON 损坏时仅返回行版本号，不自动写回原记录
     *
     * @param tableKey 表格标识
     * @return {@link SysUserTableLayoutVO} 单表列布局及版本号，无记录时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public SysUserTableLayoutVO getCurrentUserLayout(String tableKey) {
        LayoutScope scope = currentScope();
        String normalizedKey = StringUtils.trim(tableKey);
        StoredTableLayout stored = sysUserTableLayoutRepository.findByScope(
            scope.userId(), scope.tenantId(), normalizedKey);
        if (Objects.isNull(stored)) {
            return null;
        }
        if (StringUtils.isBlank(stored.layout())) {
            return SysUserTableLayoutVO.versionOnly(stored.version());
        }
        ObjectNode snapshot = JsonUtils.toObjectNode(stored.layout());
        if (Objects.isNull(snapshot)) {
            log.warn("表格列布局 JSON 损坏，保留行版本并回退默认布局: userId={}, tenantId={}, tableKey={}",
                scope.userId(), scope.tenantId(), normalizedKey);
            return SysUserTableLayoutVO.versionOnly(stored.version());
        }
        return toLayoutVO(stored.version(), snapshot, scope, normalizedKey);
    }

    /**
     * 保存当前用户在当前工作区下的单表列布局
     * <p>
     * 请求体必须带 {@code version} 键：显式 {@code null} 仅用于首次插入，命中唯一冲突报并发修改；
     * 非负整数按原版本条件更新或置空（四项列状态全空视为重置），递增并返回新版本
     *
     * @param saveDTO 表格标识、版本号与列状态
     * @return {@link SysUserTableLayoutVO} 确认写入后的列布局与新版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-28
     */
    @BizTransactional
    public SysUserTableLayoutVO saveCurrentUserLayout(SysUserTableLayoutSaveDTO saveDTO) {
        // 1. 校验请求体携带 version 键，显式 null 只用于首次插入
        LayoutScope scope = currentScope();
        if (!saveDTO.isVersionSpecified()) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.version.required");
        }
        Integer expectedVersion = saveDTO.getVersion();
        if (Objects.nonNull(expectedVersion)) {
            VersionChecks.requireVersion(expectedVersion);
        }

        // 2. 只提取四项列状态生成 JSON 快照，避免把 tableKey 或 version 写进存储内容
        String tableKey = StringUtils.trim(saveDTO.getTableKey());
        ObjectNode snapshot = JsonUtils.requirePresentFields(new StoredLayoutSnapshot(
            saveDTO.getColumnOrder(),
            saveDTO.getColumnSizing(),
            saveDTO.getColumnVisibility()));
        boolean emptySnapshot = snapshot.isEmpty();
        String layoutJson = emptySnapshot ? null : JsonUtils.toJson(snapshot);
        if (StringUtils.length(layoutJson) > MAX_LAYOUT_JSON_LENGTH) {
            log.warn("表格列布局超出长度上限，拒绝保存: userId={}, tenantId={}, tableKey={}, length={}",
                scope.userId(), scope.tenantId(), tableKey, StringUtils.length(layoutJson));
            throw BizException.i18n("system.table-layout.content.too-large");
        }

        // 3. 按是否首次建行和是否清空内容分派插入、重置或条件更新
        int nextVersion;
        if (Objects.isNull(expectedVersion)) {
            try {
                sysUserTableLayoutRepository.insertLayout(scope.userId(), scope.tenantId(), tableKey, layoutJson);
            } catch (DuplicateKeyException exception) {
                throw BizException.of(ResultCode.CONCURRENT_UPDATE);
            }
            nextVersion = 0;
        } else if (emptySnapshot) {
            VersionChecks.assertUpdated(sysUserTableLayoutRepository.resetLayout(
                scope.userId(), scope.tenantId(), tableKey, expectedVersion));
            nextVersion = expectedVersion + 1;
        } else {
            VersionChecks.assertUpdated(sysUserTableLayoutRepository.updateLayout(
                scope.userId(), scope.tenantId(), tableKey, layoutJson, expectedVersion));
            nextVersion = expectedVersion + 1;
        }

        return emptySnapshot
            ? SysUserTableLayoutVO.versionOnly(nextVersion)
            : SysUserTableLayoutVO.builder()
            .version(nextVersion)
            .columnOrder(saveDTO.getColumnOrder())
            .columnSizing(saveDTO.getColumnSizing())
            .columnVisibility(saveDTO.getColumnVisibility())
            .build();
    }

    /**
     * 按预期版本重置当前工作区下的单表列布局，保留行记录并返回新版本
     *
     * @param resetDTO 表格标识与当前已确认版本号
     * @return {@link SysUserTableLayoutVO} 仅含新版本号的空布局响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-28
     */
    @BizTransactional
    public SysUserTableLayoutVO removeCurrentUserLayout(SysUserTableLayoutResetDTO resetDTO) {
        LayoutScope scope = currentScope();
        String tableKey = StringUtils.trim(resetDTO.tableKey());
        int expectedVersion = VersionChecks.requireVersion(resetDTO.version());
        VersionChecks.assertUpdated(sysUserTableLayoutRepository.resetLayout(
            scope.userId(), scope.tenantId(), tableKey, expectedVersion));
        return SysUserTableLayoutVO.versionOnly(expectedVersion + 1);
    }

    /**
     * 解析当前会话的布局归属范围，租户工作区缺失租户 ID 时拒绝访问
     *
     * @return {@link LayoutScope} 用户与工作区作用域
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static LayoutScope currentScope() {
        Long userId = UserContextHolder.userId();
        UserContext.Session session = UserContextHolder.session();
        if (session.isPlatform()) {
            return new LayoutScope(userId, null);
        }
        Long tenantId = session.tenantId();
        if (Objects.isNull(tenantId)) {
            throw BizException.i18n("common.workspace.tenant-required");
        }
        return new LayoutScope(userId, tenantId);
    }

    /**
     * 按强类型严格绑定布局快照；结构或元素类型损坏时保留版本号并回退默认布局
     *
     * @param version  数据库行版本
     * @param snapshot 已解析的 JSON 对象
     * @param scope    当前作用域
     * @param tableKey 表格标识
     * @return {@link SysUserTableLayoutVO} 列布局响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static SysUserTableLayoutVO toLayoutVO(Integer version, ObjectNode snapshot,
                                                   LayoutScope scope, String tableKey) {
        try {
            StoredLayoutSnapshot parsed = JsonUtils.treeToValueStrict(snapshot, StoredLayoutSnapshot.class);
            return SysUserTableLayoutVO.builder()
                .version(version)
                .columnOrder(parsed.columnOrder())
                .columnSizing(parsed.columnSizing())
                .columnVisibility(parsed.columnVisibility())
                .build();
        } catch (RuntimeException exception) {
            log.warn("表格列布局字段格式异常，保留行版本并回退默认布局: userId={}, tenantId={}, tableKey={}",
                scope.userId(), scope.tenantId(), tableKey);
            return SysUserTableLayoutVO.versionOnly(version);
        }
    }

    /**
     * 持久化列布局的四项状态快照，供严格序列化与反序列化共用
     *
     * @param columnOrder      列顺序
     * @param columnSizing     列宽
     * @param columnVisibility 列显隐
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @JsonIgnoreProperties("columnPinning")
    private record StoredLayoutSnapshot(
        List<String> columnOrder,
        Map<String, Integer> columnSizing,
        Map<String, Boolean> columnVisibility
    ) {
    }

    /**
     * 列布局归属作用域
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台后台为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record LayoutScope(Long userId, Long tenantId) {
    }
}
