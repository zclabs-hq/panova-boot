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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.dto.dashboard.SysUserDashboardLayoutSaveDTO;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysUserDashboardLayoutVO;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDashboardLayoutRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.util.*;

/**
 * 个人工作台卡片布局应用服务
 * <p>
 * 平台后台与各租户工作区按 {@code (userId, workspaceType, tenantId)} 独立保存有序卡片列表，
 * 重置时清空布局内容并恢复工作台默认布局
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysUserDashboardLayoutService {

    /**
     * 允许的 12 栏栅格宽度档位集合
     */
    public static final Set<Integer> ALLOWED_SPANS = Set.of(3, 4, 6, 8, 12);

    /**
     * 单份工作台布局 JSON 的最大字符数，防止异常写入过大数据
     */
    private static final int MAX_LAYOUT_JSON_LENGTH = 64 * 1024;

    private final SysUserDashboardLayoutRepository sysUserDashboardLayoutRepository;

    /**
     * 读取当前登录用户在当前工作区下的工作台布局
     *
     * @return {@link SysUserDashboardLayoutVO} 个人工作台布局，未自定义时 {@code customized} 为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public SysUserDashboardLayoutVO getCurrentUserLayout() {
        Long userId = UserContextHolder.userId();
        WorkspaceType workspaceType = UserContextHolder.workspaceType();
        Long tenantId = UserContextHolder.tenantId();
        SysUserDashboardLayoutRepository.StoredLayout stored = sysUserDashboardLayoutRepository.findLayout(
            userId, workspaceType, tenantId);
        if (stored == null) {
            return SysUserDashboardLayoutVO.builder()
                .workspaceType(workspaceType.getCode())
                .customized(false)
                .widgets(List.of())
                .version(null)
                .build();
        }
        if (StringUtils.isBlank(stored.layoutConfig())) {
            return SysUserDashboardLayoutVO.builder()
                .workspaceType(workspaceType.getCode())
                .customized(false)
                .widgets(List.of())
                .version(stored.version())
                .build();
        }
        List<SysUserDashboardLayoutVO.WidgetItem> items = parseStoredWidgets(stored.layoutConfig(), userId);
        return SysUserDashboardLayoutVO.builder()
            .workspaceType(workspaceType.getCode())
            .customized(true)
            .widgets(items)
            .version(stored.version())
            .build();
    }

    /**
     * 保存当前登录用户在当前工作区下的工作台卡片布局
     *
     * @param saveDTO 工作台布局保存请求
     * @return {@link SysUserDashboardLayoutVO} 校验并保存后的布局及新版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @BizTransactional
    public SysUserDashboardLayoutVO saveCurrentUserLayout(SysUserDashboardLayoutSaveDTO saveDTO) {
        Long userId = UserContextHolder.userId();
        WorkspaceType currentWorkspace = UserContextHolder.workspaceType();
        Long tenantId = UserContextHolder.tenantId();
        // 1. 校验请求的工作区与当前会话一致，并检查非空版本号
        if (!Objects.equals(saveDTO.getWorkspaceType(), currentWorkspace.getCode())) {
            log.warn("工作台布局工作区不匹配: userId={}, sessionWorkspace={}, requestWorkspace={}",
                userId, currentWorkspace.getCode(), saveDTO.getWorkspaceType());
            throw BizException.i18n("system.dashboard.layout.workspace-mismatch");
        }
        Integer expectedVersion = saveDTO.getVersion();
        if (expectedVersion != null) {
            VersionChecks.requireVersion(expectedVersion);
        }

        // 2. 校验每张卡片的宽度档位并按 widgetKey 保序去重
        List<SysUserDashboardLayoutVO.WidgetItem> normalized = normalizeWidgets(saveDTO.getWidgets());

        // 3. 空列表视作清空布局内容（置 NULL），非空序列化并校验长度上限
        String layoutJson = normalized.isEmpty() ? null : JsonUtils.toJson(normalized);
        if (layoutJson != null && StringUtils.length(layoutJson) > MAX_LAYOUT_JSON_LENGTH) {
            log.warn("工作台布局内容超出上限: userId={}, workspace={}, length={}",
                userId, currentWorkspace.getCode(), StringUtils.length(layoutJson));
            throw BizException.i18n("system.dashboard.layout.content.too-large");
        }

        // 4. version 为 null 时插入新记录；否则按版本号条件更新，找不到匹配行即报冲突
        int nextVersion;
        if (expectedVersion == null) {
            try {
                sysUserDashboardLayoutRepository.insertLayout(userId, currentWorkspace, tenantId, layoutJson);
            } catch (DuplicateKeyException exception) {
                throw BizException.of(ResultCode.CONCURRENT_UPDATE);
            }
            nextVersion = 0;
        } else {
            VersionChecks.assertUpdated(sysUserDashboardLayoutRepository.updateLayout(
                userId, currentWorkspace, tenantId, layoutJson, expectedVersion));
            nextVersion = expectedVersion + 1;
        }

        return SysUserDashboardLayoutVO.builder()
            .workspaceType(currentWorkspace.getCode())
            .customized(!normalized.isEmpty())
            .widgets(normalized)
            .version(nextVersion)
            .build();
    }

    /**
     * 按预期版本清空当前登录用户在当前工作区下的自定义布局，恢复默认布局并返回新版本
     *
     * @param version 打开页面时读取到的乐观锁版本号
     * @return {@link SysUserDashboardLayoutVO} 重置后的空布局及新版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @BizTransactional
    public SysUserDashboardLayoutVO removeCurrentUserLayout(Integer version) {
        Long userId = UserContextHolder.userId();
        WorkspaceType workspaceType = UserContextHolder.workspaceType();
        Long tenantId = UserContextHolder.tenantId();
        if (version == null) {
            if (sysUserDashboardLayoutRepository.findLayout(userId, workspaceType, tenantId) != null) {
                throw BizException.of(ResultCode.CONCURRENT_UPDATE);
            }
            return SysUserDashboardLayoutVO.builder()
                .workspaceType(workspaceType.getCode())
                .customized(false)
                .widgets(List.of())
                .version(null)
                .build();
        }
        int validVersion = VersionChecks.requireVersion(version);
        VersionChecks.assertUpdated(sysUserDashboardLayoutRepository.resetLayout(
            userId, workspaceType, tenantId, validVersion));
        return SysUserDashboardLayoutVO.builder()
            .workspaceType(workspaceType.getCode())
            .customized(false)
            .widgets(List.of())
            .version(validVersion + 1)
            .build();
    }

    /**
     * 校验卡片宽度档位并按卡片标识去重保留首次顺序
     *
     * @param items 请求提交的卡片列表
     * @return {@link List} 规范化后的卡片布局列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private List<SysUserDashboardLayoutVO.WidgetItem> normalizeWidgets(List<SysUserDashboardLayoutSaveDTO.WidgetItem> items) {
        if (ObjectUtils.isEmpty(items)) {
            return List.of();
        }
        Map<String, SysUserDashboardLayoutVO.WidgetItem> deduplicated = new LinkedHashMap<>(items.size());
        for (SysUserDashboardLayoutSaveDTO.WidgetItem item : items) {
            String key = StringUtils.trim(item.getWidgetKey());
            Integer span = item.getSpan();
            if (span == null || !ALLOWED_SPANS.contains(span)) {
                throw BizException.i18n("system.dashboard.layout.span.invalid");
            }
            deduplicated.putIfAbsent(key, SysUserDashboardLayoutVO.WidgetItem.builder()
                .widgetKey(key)
                .visible(item.isVisible())
                .span(span)
                .build());
        }
        return List.copyOf(deduplicated.values());
    }

    /**
     * 解析数据库保存的卡片数组，跳过格式不正确的卡片，其余卡片仍可显示
     *
     * @param layoutJson 布局 JSON 数组文本
     * @param userId     当前用户 ID，用于异常日志定位
     * @return {@link List} 合法的卡片布局列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private List<SysUserDashboardLayoutVO.WidgetItem> parseStoredWidgets(String layoutJson, Long userId) {
        // 1. 先读取数组，单张卡片的格式错误不影响其他卡片
        List<JsonNode> parsed = JsonUtils.fromJsonList(layoutJson, JsonNode.class);
        if (ObjectUtils.isEmpty(parsed)) {
            return List.of();
        }

        // 2. 逐张转换，只保留有标识且宽度有效的卡片，沿用保存时的顺序
        List<SysUserDashboardLayoutVO.WidgetItem> valid = new ArrayList<>(parsed.size());
        for (JsonNode node : parsed) {
            SysUserDashboardLayoutVO.WidgetItem item = JsonUtils.convertValue(node, SysUserDashboardLayoutVO.WidgetItem.class);
            if (item == null || StringUtils.isBlank(item.widgetKey()) || !ALLOWED_SPANS.contains(item.span())) {
                log.warn("工作台布局中有格式不正确的卡片，已跳过: userId={}", userId);
                continue;
            }
            valid.add(item);
        }
        return List.copyOf(valid);
    }
}
