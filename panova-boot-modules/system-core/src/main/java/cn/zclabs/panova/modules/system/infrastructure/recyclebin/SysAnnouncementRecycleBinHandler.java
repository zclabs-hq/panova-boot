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

package cn.zclabs.panova.modules.system.infrastructure.recyclebin;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementStatus;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRestoreCheckDTO;
import cn.zclabs.panova.modules.system.api.recyclebin.spi.RecycleBinHandler;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.repository.SysAnnouncementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 公告回收站处理器，支持平台后台与租户工作区逻辑删除的草稿公告恢复及物理清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Component
@RequiredArgsConstructor
public class SysAnnouncementRecycleBinHandler implements RecycleBinHandler {

    /**
     * 公告回收站业务类型编码
     */
    public static final String BIZ_TYPE = "system.announcement";

    private final SysAnnouncementRepository sysAnnouncementRepository;

    @Override
    public String bizType() {
        return BIZ_TYPE;
    }

    @Override
    public String labelI18nKey() {
        return "system.recycle-bin.type.announcement";
    }

    @Override
    public WorkspaceType supportedWorkspace() {
        return WorkspaceType.ALL;
    }

    @Override
    public RecycleBinRestoreCheckDTO checkRestore(Long bizId) {
        SysAnnouncement deleted = sysAnnouncementRepository.findDeletedById(UserContextHolder.tenantId(), bizId);
        if (deleted == null) {
            return RecycleBinRestoreCheckDTO.reject("system.recycle-bin.restore.record-missing");
        }
        if (deleted.getStatus() != AnnouncementStatus.DRAFT) {
            return RecycleBinRestoreCheckDTO.reject("system.recycle-bin.restore.status-invalid");
        }
        return RecycleBinRestoreCheckDTO.ok();
    }

    @Override
    public void restore(Long bizId) {
        UserContext context = UserContextHolder.get();
        boolean restored = sysAnnouncementRepository.restoreDeleted(
            UserContextHolder.tenantId(), bizId, Instant.now(), context.userId(), context.displayName());
        VersionChecks.assertUpdated(restored);
    }

    @Override
    public void purge(Long bizId) {
        sysAnnouncementRepository.purgeDeleted(UserContextHolder.tenantId(), bizId);
    }
}
