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
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeOwnershipBuilder;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.RecycleBinStatus;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRecordCommandDTO;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRestoreCheckDTO;
import cn.zclabs.panova.modules.system.api.recyclebin.spi.RecycleBinHandler;
import cn.zclabs.panova.modules.system.application.dto.recyclebin.SysRecycleBinQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.recyclebin.SysRecycleBinTypeVO;
import cn.zclabs.panova.modules.system.controller.vo.recyclebin.SysRecycleBinVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRecycleBin;
import cn.zclabs.panova.modules.system.domain.repository.SysRecycleBinRepository;
import cn.zclabs.panova.modules.system.domain.setting.RecycleBinSetting;
import cn.zclabs.panova.modules.system.infrastructure.recyclebin.RecycleBinRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 回收站服务：登记逻辑删除的记录，按工作区分页查询，处理恢复、彻底删除与到期清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysRecycleBinService {

    /**
     * 展示标题最大长度，与数据库列宽一致
     */
    private static final int BIZ_TITLE_MAX_LENGTH = 255;

    /**
     * 单据编号最大长度，与数据库列宽一致
     */
    private static final int BIZ_NO_MAX_LENGTH = 128;

    private final FieldPermissionRegistry fieldPermissionRegistry;
    private final RecycleBinRegistry recycleBinRegistry;

    private final OperationLogRecorder operationLog;

    private final SysRecycleBinRepository sysRecycleBinRepository;

    private final SysSettingValueService sysSettingValueService;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;

    private final DataScopeOwnershipBuilder dataScopeOwnershipBuilder;

    /**
     * 登记逻辑删除记录到当前工作区回收站；若同业务类型和业务主键已有可恢复记录则幂等更新
     *
     * @param command 回收站写入命令
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @BizTransactional
    public void record(RecycleBinRecordCommandDTO command) {
        if (command == null || StringUtils.isBlank(command.bizType()) || command.bizId() == null) {
            throw new IllegalArgumentException("回收站记录缺少业务类型或业务主键");
        }

        // 1. 取当前工作区身份并计算到期时间，保留天数为 0 表示永久保留不自动清理
        UserContext context = UserContextHolder.get();
        Long tenantId = UserContextHolder.tenantId();
        WorkspaceType workspaceType = UserContextHolder.workspaceType();
        RecycleBinSetting policy = sysSettingValueService.getRecycleBinSetting(tenantId);
        Instant now = Instant.now();
        Instant expireAt = policy.retentionDays() > 0 ? now.plus(Duration.ofDays(policy.retentionDays())) : null;

        // 2. 限制摘要长度，并在没有标题时使用单号或主键
        String bizType = command.bizType().trim();
        String bizNo = StringUtils.abbreviate(StringUtils.trimToNull(command.bizNo()), BIZ_NO_MAX_LENGTH);
        String rawTitle = StringUtils.defaultIfBlank(StringUtils.trimToNull(command.bizTitle()),
            StringUtils.defaultIfBlank(bizNo, String.valueOf(command.bizId())));
        String bizTitle = StringUtils.abbreviate(rawTitle, BIZ_TITLE_MAX_LENGTH);
        Map<String, Object> sanitizedSummary = sanitizeSummary(command.snapshotSummary());

        // 3. 已有可恢复记录时更新删除信息和到期时间，首次删除时创建记录
        String operatorName = operatorName(context);
        SysRecycleBin existing = sysRecycleBinRepository.findRecyclableByBiz(tenantId, bizType, command.bizId());
        if (existing != null) {
            applyRecordFields(existing, command, bizNo, bizTitle, sanitizedSummary,
                now, context.userId(), operatorName, expireAt);
            VersionChecks.assertUpdated(sysRecycleBinRepository.update(existing));
            return;
        }

        SysRecycleBin entry = new SysRecycleBin();
        entry.setWorkspaceType(workspaceType);
        entry.setBizType(bizType);
        entry.setBizId(command.bizId());
        applyRecordFields(entry, command, bizNo, bizTitle, sanitizedSummary,
            now, context.userId(), operatorName, expireAt);
        entry.setStatus(RecycleBinStatus.RECYCLABLE);
        entry.setTenantId(tenantId);
        sysRecycleBinRepository.save(entry);
    }

    /**
     * 写入或刷新回收站记录的展示摘要、组织归属、删除人与到期时间字段
     *
     * @param entry            待更新或新建的回收站记录
     * @param command          回收站写入命令
     * @param bizNo            截断后的业务单据编号
     * @param bizTitle         截断后的业务展示标题
     * @param sanitizedSummary 清洗后的快照摘要
     * @param deletedAt        本次删除时间
     * @param deletedBy        操作人用户 ID
     * @param deletedByName    操作人展示名称
     * @param expireAt         到期自动清理时间，永久保留时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static void applyRecordFields(SysRecycleBin entry, RecycleBinRecordCommandDTO command,
                                          String bizNo, String bizTitle, Map<String, Object> sanitizedSummary,
                                          Instant deletedAt, Long deletedBy, String deletedByName, Instant expireAt) {
        entry.setBizNo(bizNo);
        entry.setBizTitle(bizTitle);
        entry.setSnapshotSummary(sanitizedSummary);
        entry.setOrgId(command.orgId());
        entry.setDeptId(command.deptId());
        entry.setDeletedAt(deletedAt);
        entry.setDeletedBy(deletedBy);
        entry.setDeletedByName(deletedByName);
        entry.setExpireAt(expireAt);
    }

    /**
     * 分页查询当前工作区回收站记录，并补充业务类型名称及处理器可用状态
     *
     * @param queryDTO 查询与分页条件
     * @return {@link RPage} 回收站分页视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public RPage<SysRecycleBinVO> page(SysRecycleBinQueryDTO queryDTO) {
        Long tenantId = UserContextHolder.tenantId();
        WorkspaceType workspaceType = UserContextHolder.workspaceType();
        SysRecycleBinQueryDTO safeQuery = Objects.requireNonNullElseGet(queryDTO, SysRecycleBinQueryDTO::new);
        boolean workspaceAdmin = RoleCode.isWorkspaceAdmin(UserContextHolder.peek());
        SysRecycleBinRepository.Visibility visibility = buildVisibility(workspaceType, safeQuery.getBizType(), workspaceAdmin);
        if (visibility.isEmpty()) {
            return RPage.of(safeQuery.normalizedPageNo(), safeQuery.normalizedPageSize(), 0, List.of());
        }
        RPage<SysRecycleBinVO> page = sysRecycleBinRepository.findPage(tenantId, safeQuery, visibility);
        Map<String, Optional<SnapshotRule>> rules = new HashMap<>();
        page.data().forEach(vo -> enrichAndSanitize(vo, workspaceType, workspaceAdmin, rules));
        return page;
    }

    /**
     * 列出当前工作区已装配且支持的回收站业务类型选项，供列表筛选下拉使用
     *
     * @return {@link List} 业务类型选项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public List<SysRecycleBinTypeVO> listTypes() {
        WorkspaceType workspaceType = UserContextHolder.workspaceType();
        return recycleBinRegistry.listByWorkspace(workspaceType).stream()
            .map(handler -> SysRecycleBinTypeVO.builder()
                .bizType(handler.bizType())
                .label(I18nUtils.getMessage(handler.labelI18nKey()))
                .build())
            .toList();
    }

    /**
     * 恢复当前工作区的一条回收站记录，校验处理器装配状态、业务恢复前提并在同一事务内还原主表与更新状态
     *
     * @param id 回收站记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @BizTransactional
    public void restore(Long id) {
        // 1. 读取当前工作区内的回收站记录并确认仍可恢复
        Long tenantId = UserContextHolder.tenantId();
        WorkspaceType workspaceType = UserContextHolder.workspaceType();
        SysRecycleBin record = requireRecyclable(tenantId, id);

        // 2. 校验业务模块处理器已装配且支持当前工作区
        RecycleBinHandler handler = requireHandler(record.getBizType(), workspaceType);

        // 3. 执行业务恢复前校验（存在性、组织部门有效性、唯一键冲突及写数据范围）
        RecycleBinRestoreCheckDTO check = handler.checkRestore(record.getBizId());
        if (check == null || !check.restorable()) {
            String messageKey = check != null && StringUtils.isNotBlank(check.messageKey())
                ? check.messageKey()
                : "system.recycle-bin.restore.rejected";
            Object[] args = check == null ? new Object[0] : check.messageArgs().toArray();
            throw BizException.i18n(messageKey, args);
        }

        // 4. 在同一事务内恢复原表逻辑删除标记并更新回收站记录状态
        handler.restore(record.getBizId());
        UserContext context = UserContextHolder.get();
        record.markRestored(Instant.now(), context.userId(), operatorName(context));
        VersionChecks.assertUpdated(sysRecycleBinRepository.update(record));

        // 5. 登记业务操作日志，原表行级恢复审计由数据库触发器自动写入
        operationLog.execute(record.getId(), StringUtils.defaultIfBlank(record.getBizNo(), record.getBizTitle()))
            .record("system.operation.recycle-bin.restore");
    }

    /**
     * 彻底删除当前工作区的一条回收站记录：物理删除原业务行及关联资源，状态改为已彻底清理
     *
     * @param id 回收站记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @BizTransactional
    public void purge(Long id) {
        // 1. 读取当前工作区内的回收站记录并确认仍可恢复
        Long tenantId = UserContextHolder.tenantId();
        WorkspaceType workspaceType = UserContextHolder.workspaceType();
        SysRecycleBin record = requireRecyclable(tenantId, id);

        // 2. 校验业务模块处理器已装配且支持当前工作区
        RecycleBinHandler handler = requireHandler(record.getBizType(), workspaceType);

        // 3. 物理删除原业务记录及关联资源，更新回收站记录状态为已彻底清理
        handler.purge(record.getBizId());
        record.markPurged();
        VersionChecks.assertUpdated(sysRecycleBinRepository.update(record));

        // 4. 记录操作日志
        operationLog.delete(record.getId(), StringUtils.defaultIfBlank(record.getBizNo(), record.getBizTitle()))
            .record("system.operation.recycle-bin.purge");
    }

    /**
     * 跨工作区按游标分批读取已到期且待清理的回收站记录，供定时任务调用
     *
     * @param now     当前时间
     * @param afterId 上一批最大主键 ID
     * @param limit   单批最大条数
     * @return {@link List} 到期记录列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public List<SysRecycleBin> listExpiredBatch(Instant now, long afterId, int limit) {
        return sysRecycleBinRepository.findExpiredBatch(now, afterId, limit);
    }

    /**
     * 在当前工作区身份下独立事务清理单条已到期记录
     * 对应业务模块未装配或记录已被并发处理时安全跳过，不抛出异常阻断整批
     *
     * @param id  回收站记录 ID
     * @param now 判定到期的参考时间
     * @return {@code boolean} 实际完成物理清理返回 true，跳过时返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @BizTransactional
    public boolean purgeExpiredSingle(Long id, Instant now) {
        // 1. 查询工作区内的回收站记录，不存在或未到期则跳过
        Long tenantId = UserContextHolder.tenantId();
        WorkspaceType workspaceType = UserContextHolder.workspaceType();
        SysRecycleBin record = sysRecycleBinRepository.findByWorkspaceAndId(tenantId, id);
        if (record == null || !record.isRecyclable() || record.getExpireAt() == null
            || !record.getExpireAt().isBefore(now)) {
            return false;
        }

        // 2. 查找当前工作区对应的业务处理器，未装配时记录告警并跳过
        Optional<RecycleBinHandler> handlerOpt = recycleBinRegistry.find(record.getBizType(), workspaceType);
        if (handlerOpt.isEmpty()) {
            log.warn("回收站到期清理跳过，未装配对应业务模块处理器: id={}, tenantId={}, bizType={}, bizId={}",
                id, tenantId, record.getBizType(), record.getBizId());
            return false;
        }

        // 3. 物理清理业务记录并更新回收站状态为已清理
        handlerOpt.get().purge(record.getBizId());
        record.markPurged();
        VersionChecks.assertUpdated(sysRecycleBinRepository.update(record));
        return true;
    }

    /**
     * 查询当前工作区内的回收站记录，确认存在且仍可恢复
     *
     * @param tenantId 租户 ID，平台后台为 {@code null}
     * @param id       回收站记录 ID
     * @return {@link SysRecycleBin} 可恢复记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private SysRecycleBin requireRecyclable(Long tenantId, Long id) {
        SysRecycleBin record = sysRecycleBinRepository.findByWorkspaceAndId(tenantId, id);
        if (record == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.recycle-bin.not-found");
        }
        if (!record.isRecyclable()) {
            throw BizException.i18n("system.recycle-bin.status.not-recyclable");
        }
        return record;
    }

    /**
     * 查找当前工作区可用的回收站处理器，对应可选模块未装配时给出明确提示
     *
     * @param bizType       业务类型编码
     * @param workspaceType 当前工作区类型
     * @return {@link RecycleBinHandler} 已装配的业务处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private RecycleBinHandler requireHandler(String bizType, WorkspaceType workspaceType) {
        return recycleBinRegistry.find(bizType, workspaceType)
            .orElseThrow(() -> {
                log.warn("回收站操作被拒绝，未装配对应业务处理器: bizType={}, workspaceType={}", bizType, workspaceType);
                return BizException.i18n("system.recycle-bin.handler.unavailable");
            });
    }

    /**
     * 为回收站分页查询构造当前查看人的业务类型与归属可见性规则
     *
     * @param workspaceType    当前工作区类型
     * @param requestedBizType 前端筛选指定的业务类型编码，可为空
     * @param workspaceAdmin   当前查看人是否为工作区管理员
     * @return {@link SysRecycleBinRepository.Visibility} 可用于下推 SQL 的可见范围规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private SysRecycleBinRepository.Visibility buildVisibility(WorkspaceType workspaceType,
                                                               String requestedBizType,
                                                               boolean workspaceAdmin) {
        // 1. 工作区内置管理员直接放行；缺少有效用户身份时返回空可见规则
        if (workspaceAdmin) {
            return SysRecycleBinRepository.Visibility.allowAll();
        }
        UserContext user = UserContextHolder.peek();
        if (user == null || user.userId() == null) {
            return new SysRecycleBinRepository.Visibility(false, Map.of());
        }

        // 2. 按工作区与业务类型收集各处理器的可读归属范围
        String normalizedBizType = StringUtils.trimToNull(requestedBizType);
        Map<String, DataScopeOwnershipBuilder.AllowedOwnership> rules = recycleBinRegistry.listByWorkspace(workspaceType)
            .stream()
            .filter(handler -> normalizedBizType == null || normalizedBizType.equals(handler.bizType()))
            .map(handler -> {
                String dataResourceCode = StringUtils.trimToNull(handler.dataResourceCode());
                if (dataResourceCode == null) {
                    return Map.entry(handler.bizType(), DataScopeOwnershipBuilder.AllowedOwnership.ALL);
                }
                return Map.entry(handler.bizType(),
                    dataScopeOwnershipBuilder.buildConservative(dataResourceCode, DataScopeAction.READ));
            })
            // 3. 过滤不可见业务并组装按业务类型映射的可见性结果
            .filter(entry -> !entry.getValue().isEmpty())
            .collect(Collectors.toMap(
                Map.Entry::getKey,
                Map.Entry::getValue,
                (_, second) -> second,
                LinkedHashMap::new));
        return new SysRecycleBinRepository.Visibility(false, rules);
    }

    /**
     * 为分页展示项补充业务类型展示名称与处理器可用标记，并按当前查看人的字段权限裁剪隐藏摘要键
     *
     * @param vo             回收站展示项
     * @param workspaceType  当前工作区类型
     * @param workspaceAdmin 当前查看人是否为工作区管理员
     * @param rules          当前页各资源的摘要过滤规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private void enrichAndSanitize(SysRecycleBinVO vo,
                                   WorkspaceType workspaceType,
                                   boolean workspaceAdmin,
                                   Map<String, Optional<SnapshotRule>> rules) {
        Optional<RecycleBinHandler> handler = recycleBinRegistry.find(vo.getBizType(), workspaceType);
        vo.setHandlerAvailable(handler.isPresent());
        vo.setBizTypeLabel(handler.map(item -> I18nUtils.getMessage(item.labelI18nKey())).orElse(vo.getBizType()));
        if (workspaceAdmin) {
            return;
        }
        if (handler.isEmpty()) {
            vo.setSnapshotSummary(null);
            return;
        }
        Map<String, Object> summary = vo.getSnapshotSummary();
        String resourceCode = StringUtils.trimToNull(handler.get().fieldPermissionResourceCode());
        if (ObjectUtils.isEmpty(summary) || resourceCode == null) {
            return;
        }

        // 同一页只计算一次各资源的过滤规则，资源未注册时不展示摘要
        Optional<SnapshotRule> rule = rules.computeIfAbsent(resourceCode, code ->
            fieldPermissionRegistry.findByCode(code).map(resource -> new SnapshotRule(
                fieldPermissionAuthorizer.hiddenFieldKeys(resource),
                fieldPermissionAuthorizer.visibleCustomFieldKeys(code))));
        vo.setSnapshotSummary(rule.map(value -> sanitizeViewerSnapshot(summary, value)).orElse(null));
    }

    /**
     * 按查看人在原业务资源上的字段权限移除隐藏固定键与不可见的扩展字段快照键
     *
     * @param summary 原始摘要
     * @param rule    当前查看人的摘要过滤规则
     * @return {@link Map} 当前查看人可见的摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Map<String, Object> sanitizeViewerSnapshot(Map<String, Object> summary, SnapshotRule rule) {
        Set<String> visibleExtKeys = rule.visibleExtKeys().orElse(null);
        Map<String, Object> sanitized = new LinkedHashMap<>();
        summary.forEach((key, value) -> {
            if (Objects.isNull(key) || rule.hiddenKeys().contains(key)) {
                return;
            }
            if (key.startsWith(FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX) || key.startsWith("extFields.")) {
                String rawKey = StringUtils.substringAfter(key, '.');
                if (FieldPermissionAuthorizer.isExtKeyVisible(rawKey, visibleExtKeys, rule.hiddenKeys())) {
                    sanitized.put(key, value);
                }
                return;
            }
            if ("extFields".equals(key) || "ext_fields".equals(key)) {
                FieldPermissionAuthorizer.parseAndFilterExtFields(value, visibleExtKeys, rule.hiddenKeys())
                    .filter(ObjectUtils::isNotEmpty)
                    .ifPresent(filteredExt -> sanitized.put(key, Collections.unmodifiableMap(filteredExt)));
                return;
            }
            sanitized.put(key, value);
        });
        return Collections.unmodifiableMap(sanitized);
    }

    /**
     * 当前查看人在单个业务资源下的摘要过滤规则
     *
     * @param hiddenKeys     隐藏字段键
     * @param visibleExtKeys 可见的自定义字段键，未接管字段目录时为 {@link Optional#empty()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record SnapshotRule(Set<String> hiddenKeys, Optional<Set<String>> visibleExtKeys) {
    }

    /**
     * 去掉空键、空值和疑似敏感的字段，摘要里不留密钥类内容
     *
     * @param source 原始摘要映射
     * @return {@link Map} 清洗后的只读摘要，为空时返回空映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Map<String, Object> sanitizeSummary(Map<String, Object> source) {
        if (ObjectUtils.isEmpty(source)) {
            return Map.of();
        }
        return source.entrySet().stream()
            .filter(entry -> entry.getValue() != null)
            .filter(entry -> {
                String key = StringUtils.trimToNull(entry.getKey());
                return key != null && !ApiPayloadCapturer.isSensitiveKey(key);
            })
            .collect(Collectors.toMap(
                entry -> entry.getKey().trim(),
                Map.Entry::getValue,
                (_, second) -> second,
                LinkedHashMap::new));
    }

    /**
     * 按真实姓名、昵称、账号顺序提取当前操作人展示名称
     *
     * @param context 当前用户上下文
     * @return {@link String} 操作人名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String operatorName(UserContext context) {
        return context == null ? null : context.displayName();
    }
}
