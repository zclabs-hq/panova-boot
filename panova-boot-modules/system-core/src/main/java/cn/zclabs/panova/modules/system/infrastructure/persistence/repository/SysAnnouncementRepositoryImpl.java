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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementStatus;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementTargetTenantMode;
import cn.zclabs.panova.modules.system.application.assembler.SysAnnouncementAssembler;
import cn.zclabs.panova.modules.system.application.dto.announcement.SysAnnouncementQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementVO;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.repository.SysAnnouncementRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysAnnouncementDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysAnnouncementMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * 公告仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Repository
@RequiredArgsConstructor
public class SysAnnouncementRepositoryImpl implements SysAnnouncementRepository {

    /**
     * 正文属性名，候选列表不读取正文
     */
    private static final String CONTENT_PROPERTY = "content";

    private final SysAnnouncementMapper sysAnnouncementMapper;

    private final SysAnnouncementAssembler sysAnnouncementAssembler;

    @Override
    public void save(SysAnnouncement announcement) {
        SysAnnouncementDO dataObject = sysAnnouncementAssembler.toDO(announcement);
        sysAnnouncementMapper.insert(dataObject);
        announcement.setId(dataObject.getId());
        announcement.setVersion(dataObject.getVersion());
    }

    @Override
    public SysAnnouncement findById(Long tenantId, Long id) {
        LambdaQueryWrapper<SysAnnouncementDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysAnnouncementDO::getId, id)
            .build();
        return sysAnnouncementAssembler.toEntity(sysAnnouncementMapper.selectOne(wrapper));
    }

    @Override
    public SysAnnouncementVO findVOById(Long tenantId, Long id) {
        LambdaQueryWrapper<SysAnnouncementDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysAnnouncementDO::getId, id)
            .build();
        return sysAnnouncementAssembler.toVO(sysAnnouncementMapper.selectOne(wrapper));
    }

    @Override
    public SysAnnouncement findAnyById(Long id) {
        return sysAnnouncementAssembler.toEntity(sysAnnouncementMapper.selectById(id));
    }

    @Override
    public RPage<SysAnnouncementVO> findPage(Long tenantId, SysAnnouncementQueryDTO queryDTO) {
        LambdaQueryWrapper<SysAnnouncementDO> wrapper = workspaceConditions(tenantId)
            .like(SysAnnouncementDO::getTitle, StringUtils.trimToNull(queryDTO.getTitle()))
            .like(SysAnnouncementDO::getAnnouncementNo, StringUtils.trimToNull(queryDTO.getAnnouncementNo()))
            .eq(SysAnnouncementDO::getSectionCode, StringUtils.trimToNull(queryDTO.getSectionCode()))
            .eq(SysAnnouncementDO::getStatus, StringUtils.trimToNull(queryDTO.getStatus()))
            .orderByDesc(SysAnnouncementDO::getUpdatedAt, SysAnnouncementDO::getId)
            .build();
        IPage<SysAnnouncementDO> page = sysAnnouncementMapper.selectPage(PageSupport.toPage(queryDTO), wrapper);
        return PageSupport.toResult(page).map(sysAnnouncementAssembler::toVO);
    }

    @Override
    public List<SysAnnouncement> findLiveInWorkspace(Long tenantId, Instant now) {
        LambdaQueryWrapper<SysAnnouncementDO> wrapper = liveConditions(tenantId, now)
            .orderByDesc(SysAnnouncementDO::getPublishedAt, SysAnnouncementDO::getId)
            .build()
            .select(SysAnnouncementDO.class, field -> !CONTENT_PROPERTY.equals(field.getProperty()));
        return sysAnnouncementMapper.selectList(wrapper).stream().map(sysAnnouncementAssembler::toEntity).toList();
    }

    @Override
    public SysAnnouncement findLiveInWorkspaceById(Long tenantId, Long id, Instant now) {
        LambdaQueryWrapper<SysAnnouncementDO> wrapper = liveConditions(tenantId, now)
            .eqAlways(SysAnnouncementDO::getId, id)
            .build();
        return sysAnnouncementAssembler.toEntity(sysAnnouncementMapper.selectOne(wrapper));
    }

    @Override
    public boolean update(SysAnnouncement announcement) {
        SysAnnouncementDO dataObject = sysAnnouncementAssembler.toDO(announcement);
        boolean updated = sysAnnouncementMapper.updateById(dataObject) > 0;
        if (updated && dataObject.getVersion() != null) {
            announcement.setVersion(dataObject.getVersion());
        }
        return updated;
    }

    @Override
    public boolean updateScheduleDraft(Long tenantId, Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SysAnnouncementDO> wrapper = transitionConditions(
            tenantId, id, AnnouncementStatus.DRAFT, expectedVersion)
            .set(SysAnnouncementDO::getStatus, AnnouncementStatus.SCHEDULED.name())
            .set(SysAnnouncementDO::getPublishError, null)
            .build();
        return sysAnnouncementMapper.update(null, wrapper) > 0;
    }

    @Override
    public boolean updatePublished(SysAnnouncement announcement, AnnouncementStatus expectedStatus, Integer expectedVersion) {
        LambdaUpdateWrapper<SysAnnouncementDO> wrapper = transitionConditions(
            announcement.getTenantId(), announcement.getId(), expectedStatus, expectedVersion)
            .set(SysAnnouncementDO::getAnnouncementNo, announcement.getAnnouncementNo())
            .set(SysAnnouncementDO::getPublishedAt, announcement.getPublishedAt())
            .set(SysAnnouncementDO::getMessageId, announcement.getMessageId())
            .set(SysAnnouncementDO::getStatus, AnnouncementStatus.PUBLISHED.name())
            .set(SysAnnouncementDO::getPublishError, null)
            .build();
        return sysAnnouncementMapper.update(null, wrapper) > 0;
    }

    @Override
    public boolean updateCancelSchedule(Long tenantId, Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SysAnnouncementDO> wrapper = transitionConditions(
            tenantId, id, AnnouncementStatus.SCHEDULED, expectedVersion)
            .set(SysAnnouncementDO::getStatus, AnnouncementStatus.DRAFT.name())
            .set(SysAnnouncementDO::getPublishError, null)
            .build();
        return sysAnnouncementMapper.update(null, wrapper) > 0;
    }

    @Override
    public boolean updateWithdraw(Long tenantId, Long id, String reason, Instant withdrawnAt, Integer expectedVersion) {
        LambdaUpdateWrapper<SysAnnouncementDO> wrapper = transitionConditions(
            tenantId, id, AnnouncementStatus.PUBLISHED, expectedVersion)
            .set(SysAnnouncementDO::getStatus, AnnouncementStatus.WITHDRAWN.name())
            .set(SysAnnouncementDO::getWithdrawnAt, withdrawnAt)
            .set(SysAnnouncementDO::getWithdrawReason, reason)
            .build();
        return sysAnnouncementMapper.update(null, wrapper) > 0;
    }

    @Override
    public boolean updateExpiredById(Long tenantId, Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SysAnnouncementDO> wrapper = transitionConditions(
            tenantId, id, AnnouncementStatus.SCHEDULED, expectedVersion)
            .set(SysAnnouncementDO::getStatus, AnnouncementStatus.EXPIRED.name())
            .build();
        return sysAnnouncementMapper.update(null, wrapper) > 0;
    }

    @Override
    public boolean updatePublishError(Long tenantId, Long id, String error, Integer expectedVersion) {
        LambdaUpdateWrapper<SysAnnouncementDO> wrapper = transitionConditions(
            tenantId, id, AnnouncementStatus.SCHEDULED, expectedVersion)
            .set(SysAnnouncementDO::getPublishError, error)
            .build();
        return sysAnnouncementMapper.update(null, wrapper) > 0;
    }

    @Override
    public boolean removeDraft(Long tenantId, Long id, Integer expectedVersion) {
        LambdaUpdateWrapper<SysAnnouncementDO> wrapper = transitionConditions(
            tenantId, id, AnnouncementStatus.DRAFT, expectedVersion)
            .set(SysAnnouncementDO::getDeleted, FlagUtils.toValue(true))
            .build();
        return sysAnnouncementMapper.update(null, wrapper) > 0;
    }

    /**
     * 构造按工作区、来源状态与乐观锁版本约束的条件更新，同时递增版本并刷新审计字段
     *
     * @param tenantId        租户 ID，平台公告为 {@code null}
     * @param id              公告 ID
     * @param expectedStatus  预期来源状态
     * @param expectedVersion 预期乐观锁版本号
     * @return {@link UpdateConditions} 条件更新构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static UpdateConditions<SysAnnouncementDO> transitionConditions(Long tenantId, Long id,
                                                                            AnnouncementStatus expectedStatus,
                                                                            Integer expectedVersion) {
        return UpdateConditions.lambda(SysAnnouncementDO.class)
            .eq(SysAnnouncementDO::getId, id)
            .eq(SysAnnouncementDO::getStatus, expectedStatus.name())
            .eq(SysAnnouncementDO::getVersion, expectedVersion)
            .eq(SysAnnouncementDO::getDeleted, FlagUtils.toValue(false))
            .workspace(SysAnnouncementDO::getTenantId, tenantId)
            .setSql("version = version + 1")
            .setUpdateAudit();
    }

    @Override
    public List<SysAnnouncement> findDuePublish(int limit) {
        return sysAnnouncementMapper.selectDuePublish(limit).stream().map(sysAnnouncementAssembler::toEntity).toList();
    }

    @Override
    public int updateExpired() {
        return sysAnnouncementMapper.updateExpired();
    }

    @Override
    public SysAnnouncement findDeletedById(Long tenantId, Long id) {
        return sysAnnouncementAssembler.toEntity(sysAnnouncementMapper.selectDeletedById(tenantId, id));
    }

    @Override
    public boolean restoreDeleted(Long tenantId, Long id, Instant updatedAt, Long updatedBy, String updatedByName) {
        return sysAnnouncementMapper.updateRestoreDeleted(tenantId, id, updatedAt, updatedBy, updatedByName) == 1;
    }

    @Override
    public boolean purgeDeleted(Long tenantId, Long id) {
        return sysAnnouncementMapper.deletePurgedById(tenantId, id) > 0;
    }

    /**
     * 指定工作区自己的公告
     *
     * @param tenantId 工作区，平台为空
     * @return {@link QueryConditions} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static QueryConditions<SysAnnouncementDO> workspaceConditions(Long tenantId) {
        QueryConditions<SysAnnouncementDO> conditions = QueryConditions.lambda(SysAnnouncementDO.class);
        if (tenantId == null) {
            return conditions.isNull(SysAnnouncementDO::getTenantId);
        }
        return conditions.eqAlways(SysAnnouncementDO::getTenantId, tenantId);
    }

    /**
     * 工作区内当前对外可见的公告：已发布、到了发布时间且未过期
     *
     * @param tenantId 工作区，平台为空
     * @param now      当前时间
     * @return {@link QueryConditions} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static QueryConditions<SysAnnouncementDO> liveConditions(Long tenantId, Instant now) {
        QueryConditions<SysAnnouncementDO> conditions = QueryConditions.lambda(SysAnnouncementDO.class)
            .eqAlways(SysAnnouncementDO::getStatus, AnnouncementStatus.PUBLISHED.name())
            .le(SysAnnouncementDO::getPublishedAt, now)
            .and(expire -> expire.isNull(SysAnnouncementDO::getExpireAt).or().gt(SysAnnouncementDO::getExpireAt, now));
        if (tenantId == null) {
            return conditions.isNull(SysAnnouncementDO::getTenantId);
        }
        // 本租户发布的公告，或投放到本租户的平台公告；公告表不受租户插件约束，平台公告须按投放租户筛选
        return conditions.and(scope -> scope.eqAlways(SysAnnouncementDO::getTenantId, tenantId)
            .or(platform -> platform.isNull(SysAnnouncementDO::getTenantId)
                .and(target -> target.eqAlways(SysAnnouncementDO::getTargetTenantMode,
                        AnnouncementTargetTenantMode.ALL.name())
                    .or(specified -> specified.build()
                        .apply("target_tenant_ids @> jsonb_build_array({0}::bigint)", tenantId)))));
    }
}
