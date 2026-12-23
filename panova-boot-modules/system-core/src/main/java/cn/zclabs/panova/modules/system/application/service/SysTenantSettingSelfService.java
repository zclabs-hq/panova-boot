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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;

/**
 * 租户自助设置应用服务，所有租户 ID 固定取自当前会话
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysTenantSettingSelfService {

    private final SysSettingValueService sysSettingValueService;

    /**
     * @return {@link SysSettingViewVO} 当前租户生效设置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public SysSettingViewVO getSettings() {
        return sysSettingValueService.getTenantSelfSettingsForEdit(currentTenantId());
    }

    /**
     * @param saveDTO 设置组保存请求
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public Long save(SysSettingValueSaveDTO saveDTO) {
        return sysSettingValueService.saveTenantSelf(currentTenantId(), saveDTO);
    }

    /**
     * @param settingKey 设置组 key
     * @param id         预期设置值记录 ID
     * @param version    预期设置值乐观锁版本
     * @return {@code boolean} 是否发生变化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean removeValue(String settingKey, Long id, Integer version) {
        return sysSettingValueService.removeTenantSelfValue(currentTenantId(), settingKey, id, version);
    }

    /**
     * 获取当前会话租户 ID；非租户工作区调用时拒绝继续处理
     *
     * @return {@link Long} 当前租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private Long currentTenantId() {
        Long tenantId = UserContextHolder.tenantId();
        if (ObjectUtils.isEmpty(tenantId)) {
            log.warn("租户自助设置访问被拒绝: reason=missingTenantContext");
            throw BizException.i18n("common.workspace.tenant-required");
        }
        return tenantId;
    }
}
