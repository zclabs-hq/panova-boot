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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.modules.system.api.enums.MessageSourceType;
import cn.zclabs.panova.modules.system.api.enums.MessageStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageAssembler;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.model.MessageClaim;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 消息仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@Repository
@RequiredArgsConstructor
public class SysMessageRepositoryImpl implements SysMessageRepository {

    private final SysMessageMapper sysMessageMapper;

    private final SysMessageAssembler sysMessageAssembler;

    @Override
    public void lockBizKey(Long tenantId, String sceneCode, String bizKey) {
        sysMessageMapper.selectBizKeyLock("sys_message:%s:%s:%s".
            formatted(UserContext.Session.scope(tenantId, Chars.COLON), sceneCode, bizKey));
    }

    @Override
    public SysMessage findByBizKey(Long tenantId, String sceneCode, String bizKey) {
        LambdaQueryWrapper<SysMessageDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysMessageDO::getSceneCode, sceneCode)
            .eqAlways(SysMessageDO::getBizKey, bizKey)
            .build();
        return sysMessageAssembler.toEntity(sysMessageMapper.selectOne(wrapper));
    }

    @Override
    public SysMessage findById(Long tenantId, Long id) {
        LambdaQueryWrapper<SysMessageDO> wrapper = workspaceConditions(tenantId)
            .eqAlways(SysMessageDO::getId, id)
            .build();
        return sysMessageAssembler.toEntity(sysMessageMapper.selectOne(wrapper));
    }

    @Override
    public RPage<SysMessageVO> findPage(Long tenantId, SysMessageQueryDTO queryDTO) {
        QueryConditions<SysMessageDO> conditions = java.util.Objects.equals(WorkspaceType.ALL.getCode(), queryDTO.getWorkspace())
            ? QueryConditions.lambda(SysMessageDO.class) : workspaceConditions(tenantId);
        LambdaQueryWrapper<SysMessageDO> wrapper = conditions
            .eq(SysMessageDO::getSceneCode, queryDTO.getSceneCode())
            .eq(SysMessageDO::getSourceType, queryDTO.getSourceType())
            .eq(SysMessageDO::getStatus, queryDTO.getStatus())
            .like(SysMessageDO::getTitle, StringUtils.trimToNull(queryDTO.getTitle()))
            .like(SysMessageDO::getBizKey, queryDTO.getBizKey())
            .orderByDesc(SysMessageDO::getCreatedAt, SysMessageDO::getId)
            .build();
        IPage<SysMessageDO> page = sysMessageMapper.selectPage(PageSupport.toPage(queryDTO), wrapper);
        return PageSupport.toResult(page).map(sysMessageAssembler::toVO);
    }

    @Override
    public void save(SysMessage message) {
        SysMessageDO dataObject = sysMessageAssembler.toDO(message);
        sysMessageMapper.insert(dataObject);
        message.setId(dataObject.getId());
    }

    @Override
    public List<MessageClaim> updateClaimDue(int limit, Duration stale) {
        return sysMessageMapper.updateClaimDue(limit, stale.toSeconds()).stream()
            .map(dataObject -> new MessageClaim(dataObject.getId(), dataObject.getTenantId(), dataObject.getUpdatedAt()))
            .toList();
    }

    @Override
    public SysMessage findClaimed(Long id) {
        return sysMessageAssembler.toEntity(sysMessageMapper.selectClaimed(id));
    }

    @Override
    public boolean update(SysMessage message) {
        return sysMessageMapper.updateById(sysMessageAssembler.toDO(message)) > 0;
    }

    @Override
    public void updateTitleIfAbsent(Long id, String title) {
        String value = StringUtils.trimToNull(title);
        if (value == null) {
            return;
        }
        LambdaUpdateWrapper<SysMessageDO> wrapper = UpdateConditions.lambda(SysMessageDO.class)
            .set(SysMessageDO::getTitle, value)
            .eq(SysMessageDO::getId, id)
            .isNull(SysMessageDO::getTitle)
            .build();
        sysMessageMapper.update(null, wrapper);
    }

    @Override
    public boolean updateCanceled(Long tenantId, Long id) {
        LambdaUpdateWrapper<SysMessageDO> wrapper = UpdateConditions.lambda(SysMessageDO.class)
            .set(SysMessageDO::getStatus, MessageStatus.CANCELED.name())
            .set(SysMessageDO::getUpdatedAt, Instant.now())
            .setSql("version = version + 1")
            .eq(SysMessageDO::getId, id)
            .in(SysMessageDO::getStatus, MessageStatus.CANCELABLE.stream().map(Enum::name).toList())
            .workspace(SysMessageDO::getTenantId, tenantId)
            .build();
        return sysMessageMapper.update(null, wrapper) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Override
    public boolean updateScheduledSendAt(Long tenantId, Long id, Instant sendAt, Integer expectedVersion) {
        // 只认 SCHEDULED 且版本匹配，发送器领取时先把状态改为 PREPARING，条件更新与领取互斥
        LambdaUpdateWrapper<SysMessageDO> wrapper = UpdateConditions.lambda(SysMessageDO.class)
            .set(SysMessageDO::getSendAt, sendAt)
            .set(SysMessageDO::getUpdatedAt, Instant.now())
            .setSql("version = version + 1")
            .eq(SysMessageDO::getId, id)
            .eq(SysMessageDO::getSourceType, MessageSourceType.MANUAL.name())
            .eq(SysMessageDO::getStatus, MessageStatus.SCHEDULED.name())
            .eq(SysMessageDO::getVersion, expectedVersion)
            .workspace(SysMessageDO::getTenantId, tenantId)
            .build();
        return sysMessageMapper.update(null, wrapper) > 0;
    }

    /**
     * 按工作区限定：平台只看平台消息，租户只看本租户
     *
     * @param tenantId 工作区，平台为空
     * @return {@link QueryConditions} 查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static QueryConditions<SysMessageDO> workspaceConditions(Long tenantId) {
        return QueryConditions.lambda(SysMessageDO.class)
            .workspace(SysMessageDO::getTenantId, tenantId);
    }

    @Override
    public void updateSummary(Long id) {
        sysMessageMapper.selectLock(id);
        sysMessageMapper.updateSummary(id);
    }

    @Override
    public Instant findLatestCreatedAt(String sceneCode, Long sourceId) {
        LambdaQueryWrapper<SysMessageDO> wrapper = QueryConditions.lambda(SysMessageDO.class)
            .select(SysMessageDO::getId, SysMessageDO::getCreatedAt)
            .eqAlways(SysMessageDO::getSceneCode, sceneCode)
            .eqAlways(SysMessageDO::getSourceId, sourceId)
            .orderByDesc(SysMessageDO::getCreatedAt)
            .build()
            .last("LIMIT 1");
        SysMessageDO latest = sysMessageMapper.selectOne(wrapper);
        return latest == null ? null : latest.getCreatedAt();
    }

    @Override
    public boolean existsBySourceAndBizKey(String sceneCode, Long sourceId, String bizKey) {
        LambdaQueryWrapper<SysMessageDO> wrapper = QueryConditions.lambda(SysMessageDO.class)
            .eqAlways(SysMessageDO::getSceneCode, sceneCode)
            .eqAlways(SysMessageDO::getSourceId, sourceId)
            .eqAlways(SysMessageDO::getBizKey, bizKey)
            .build();
        return sysMessageMapper.exists(wrapper);
    }

    @Override
    public SysMessage findRecordById(Long id) {
        return sysMessageAssembler.toEntity(sysMessageMapper.selectById(id));
    }
}
