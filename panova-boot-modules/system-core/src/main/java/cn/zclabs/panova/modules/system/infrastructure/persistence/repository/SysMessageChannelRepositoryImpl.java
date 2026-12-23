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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageChannelAssembler;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageChannelRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageChannelDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMessageChannelMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;

/**
 * 渠道账号仓储实现；表只属于平台，读取不追加租户条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@Repository
@RequiredArgsConstructor
public class SysMessageChannelRepositoryImpl
    extends AbstractRepositoryImpl<SysMessageChannel, SysMessageChannelVO, SysMessageChannelQueryDTO,
    SysMessageChannelDO, SysMessageChannelMapper>
    implements SysMessageChannelRepository {

    private final SysMessageChannelMapper sysMessageChannelMapper;

    private final SysMessageChannelAssembler sysMessageChannelAssembler;

    @Override
    protected SysMessageChannelMapper mapper() {
        return sysMessageChannelMapper;
    }

    @Override
    protected SysMessageChannelAssembler assembler() {
        return sysMessageChannelAssembler;
    }

    @Override
    public List<SysMessageChannel> findAll() {
        LambdaQueryWrapper<SysMessageChannelDO> wrapper = QueryConditions.lambda(SysMessageChannelDO.class)
            .select(SysMessageChannelDO::getId, SysMessageChannelDO::getCode, SysMessageChannelDO::getName,
                SysMessageChannelDO::getChannelType, SysMessageChannelDO::getProvider,
                SysMessageChannelDO::getIsDefault, SysMessageChannelDO::getRateLimit,
                SysMessageChannelDO::getStatus, SysMessageChannelDO::getVersion)
            .orderByAsc(SysMessageChannelDO::getChannelType, SysMessageChannelDO::getCode)
            .build();
        return findEntityList(wrapper);
    }

    @Override
    public List<SysMessageChannel> findDeliveryAccounts(Set<String> codes, Set<String> defaultTypes) {
        if (codes.isEmpty() && defaultTypes.isEmpty()) {
            return List.of();
        }
        QueryConditions<SysMessageChannelDO> conditions = QueryConditions.lambda(SysMessageChannelDO.class)
            .select(SysMessageChannelDO::getCode, SysMessageChannelDO::getName, SysMessageChannelDO::getProvider,
                SysMessageChannelDO::getChannelType, SysMessageChannelDO::getIsDefault, SysMessageChannelDO::getStatus,
                SysMessageChannelDO::getConfig)
            .in(SysMessageChannelDO::getCode, codes);
        if (!defaultTypes.isEmpty()) {
            conditions.or(defaults -> defaults.in(SysMessageChannelDO::getChannelType, defaultTypes)
                .eq(SysMessageChannelDO::getIsDefault, FlagUtils.toValue(true))
                .eq(SysMessageChannelDO::getStatus, CommonStatus.ENABLED.getCode()));
        }
        return findEntityList(conditions.orderByAsc(SysMessageChannelDO::getChannelType, SysMessageChannelDO::getCode).build());
    }

    @Override
    public SysMessageChannel findByCode(String code) {
        if (StringUtils.isBlank(code)) {
            return null;
        }
        SysMessageChannelDO dataObject = sysMessageChannelMapper.selectOne(
            QueryConditions.lambda(SysMessageChannelDO.class).eqAlways(SysMessageChannelDO::getCode, code).build());
        return sysMessageChannelAssembler.toEntity(dataObject);
    }

    @Override
    public boolean existsAnyByCode(String code) {
        return sysMessageChannelMapper.selectCodeCount(code) > 0;
    }

    @Override
    public int updateStatus(Long id, Integer status) {
        UpdateConditions<SysMessageChannelDO> conditions = UpdateConditions.lambda(SysMessageChannelDO.class)
            .eq(SysMessageChannelDO::getId, id)
            .ne(SysMessageChannelDO::getStatus, status)
            .set(SysMessageChannelDO::getStatus, status)
            .setSql("version = version + 1");
        if (CommonStatus.DISABLED.matches(status)) {
            conditions.eq(SysMessageChannelDO::getIsDefault, FlagUtils.toValue(false));
        }
        return sysMessageChannelMapper.update(null, conditions.build());
    }

    @Override
    public int clearDefault(String channelType) {
        LambdaUpdateWrapper<SysMessageChannelDO> wrapper = UpdateConditions.lambda(SysMessageChannelDO.class)
            .eq(SysMessageChannelDO::getChannelType, channelType)
            .eq(SysMessageChannelDO::getIsDefault, FlagUtils.toValue(true))
            .set(SysMessageChannelDO::getIsDefault, FlagUtils.toValue(false))
            .setSql("version = version + 1")
            .build();
        return sysMessageChannelMapper.update(null, wrapper);
    }

    @Override
    public int markDefault(Long id) {
        LambdaUpdateWrapper<SysMessageChannelDO> wrapper = UpdateConditions.lambda(SysMessageChannelDO.class)
            .eq(SysMessageChannelDO::getId, id)
            .eq(SysMessageChannelDO::getStatus, CommonStatus.ENABLED.getCode())
            .eq(SysMessageChannelDO::getIsDefault, FlagUtils.toValue(false))
            .set(SysMessageChannelDO::getIsDefault, FlagUtils.toValue(true))
            .setSql("version = version + 1")
            .build();
        return sysMessageChannelMapper.update(null, wrapper);
    }

    /**
     * 名称或编码关键字、渠道类型、驱动和状态筛选，按渠道类型分组，默认账号在前
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    public RPage<SysMessageChannelVO> findPage(SysMessageChannelQueryDTO queryDTO) {
        String keyword = queryDTO.getKeyword();
        QueryConditions<SysMessageChannelDO> conditions = QueryConditions.lambda(SysMessageChannelDO.class)
            .eq(SysMessageChannelDO::getChannelType, StringUtils.trimToNull(queryDTO.getChannelType()))
            .eq(SysMessageChannelDO::getProvider, StringUtils.trimToNull(queryDTO.getProvider()))
            .eq(SysMessageChannelDO::getStatus, queryDTO.getStatus());
        if (StringUtils.isNotBlank(keyword)) {
            conditions.and(nested -> nested.likeAlways(SysMessageChannelDO::getName, keyword)
                .or()
                .likeAlways(SysMessageChannelDO::getCode, keyword));
        }
        LambdaQueryWrapper<SysMessageChannelDO> wrapper = conditions
            .orderByAsc(SysMessageChannelDO::getChannelType)
            .orderByDesc(SysMessageChannelDO::getIsDefault)
            .orderByAsc(SysMessageChannelDO::getCreatedAt, SysMessageChannelDO::getId)
            .build();
        return findPage(queryDTO, wrapper);
    }
}
