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

package cn.zclabs.panova.modules.log.application.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.security.BizAccessProvider;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.log.api.LogOperationTaskApi;
import cn.zclabs.panova.modules.log.api.dto.OperationTaskAccessDTO;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.domain.entity.LogOperation;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.repository.LogOperationRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 根据操作日志的可见范围和当前用户的权限，判断能否查看关联任务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Service
@RequiredArgsConstructor
public class LogOperationTaskApiService implements LogOperationTaskApi {

    /**
     * 操作日志详情权限码
     */
    private static final String PERMISSION_OPERATION_DETAIL = "log:operation:detail";

    /**
     * 单据操作历史查看权限码
     */
    private static final String PERMISSION_OPERATION_HISTORY_VIEW = "log:operation-history:view";

    private final LogOperationRepository logOperationRepository;

    private final LogQueryGuard logQueryGuard;

    private final List<BizAccessProvider> accessProviders;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public Optional<OperationTaskAccessDTO> getTaskAccess(UUID operationId) {
        if (operationId == null) {
            return Optional.empty();
        }
        LogQueryScope scope = logQueryGuard.currentScope();
        Optional<LogOperation> operationOpt = logOperationRepository.findOperation(operationId, scope);
        if (operationOpt.isEmpty()) {
            return Optional.empty();
        }
        LogOperation operation = operationOpt.get();
        Map<String, Object> extra = JsonUtils.toObjectMap(operation.extra());
        Long taskId = parseLong(extra.get(OperationLogRecorder.TASK_ID_KEY));
        if (taskId == null) {
            return Optional.empty();
        }
        Long bizId = parseLong(operation.bizId());
        boolean accessible = hasReadAccess(bizId);
        return Optional.of(OperationTaskAccessDTO.builder()
            .operationId(operation.id())
            .taskId(taskId)
            .bizId(bizId)
            .bizNo(operation.bizNo())
            .tenantId(operation.tenantId())
            .accessible(accessible)
            .build());
    }

    /**
     * 有日志详情权限即可查看，否则须同时拥有单据历史查看权限和对应单据的读权限
     *
     * @param bizId 关联单据 ID，可为空
     * @return {@code boolean} 有权读取时返回 true，否则返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private boolean hasReadAccess(Long bizId) {
        if (StpUtil.hasPermission(PERMISSION_OPERATION_DETAIL)) {
            return true;
        }
        return bizId != null
            && StpUtil.hasPermission(PERMISSION_OPERATION_HISTORY_VIEW)
            && ObjectUtils.isNotEmpty(accessProviders)
            && accessProviders.stream().anyMatch(provider -> provider.canRead(bizId));
    }

    /**
     * 将数字或文本转为长整数，文本为空或格式无效时返回 {@code null}
     *
     * @param value 原始值
     * @return {@link Long} 长整数或 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Long parseLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = Objects.toString(value, null);
        if (StringUtils.isBlank(text)) {
            return null;
        }
        try {
            return Long.valueOf(text.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
