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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.infrastructure.persistence.mybatis.PageSupport;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterSql;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysUserAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 系统用户仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Repository
@RequiredArgsConstructor
public class SysUserRepositoryImpl
    extends AbstractRepositoryImpl<SysUser, SysUserVO, SysUserQueryDTO, SysUserDO, SysUserMapper> implements SysUserRepository {

    private final SysUserMapper sysUserMapper;

    private final SysUserAssembler sysUserAssembler;

    private final TableFilterCompiler tableFilterCompiler;

    @Override
    protected SysUserMapper mapper() {
        return sysUserMapper;
    }

    @Override
    protected SysUserAssembler assembler() {
        return sysUserAssembler;
    }

    @Override
    public List<Long> findIdsByKeyword(String keyword) {
        if (StringUtils.isBlank(keyword)) {
            return List.of();
        }
        // 账号 / 真实姓名 / 昵称任一命中即视为匹配，只查询主键，减少跨业务查询的数据量
        LambdaQueryWrapper<SysUserDO> wrapper = QueryConditions.lambda(SysUserDO.class)
            .select(SysUserDO::getId)
            .and(condition -> condition.likeAlways(SysUserDO::getAccount, keyword)
                .or()
                .likeAlways(SysUserDO::getRealName, keyword)
                .or()
                .likeAlways(SysUserDO::getNickname, keyword))
            .build();
        return sysUserMapper.selectList(wrapper).stream().map(SysUserDO::getId).toList();
    }

    @Override
    public RPage<SysUserVO> findPage(SysUserQueryDTO queryDTO) {
        // 未分配组织查询需按当前租户成员限定范围，租户 ID 由登录上下文确定，工作区列表仅在租户身份下访问
        Long tenantId = UserContextHolder.tenantId();
        IPage<SysUserDO> page = PageSupport.toPage(queryDTO);
        TableFilterSql filterSql = tableFilterCompiler.compile(queryDTO);
        IPage<SysUserDO> userPage = sysUserMapper.selectAdvancedPage(page, queryDTO, tenantId, filterSql);
        RPage<SysUserVO> result = PageSupport.toResult(userPage).map(sysUserAssembler::toVO);

        // 本页一次查出共享账号，前端据此禁用编辑和重置密码
        Set<Long> sharedIds = Set.copyOf(findSharedAccountIds(tenantId, result.data().stream().map(SysUserVO::getId).toList()));
        result.data().forEach(user -> user.setSharedAccountFlag(sharedIds.contains(user.getId())));
        return result;
    }

    @Override
    public RPage<SysUserVO> findPlatformPage(SysPlatformUserQueryDTO queryDTO) {
        // 所有用户默认持有 COMMON_USER，判定平台身份时必须排除该基础角色
        IPage<SysUserDO> page = PageSupport.toPage(queryDTO);
        String baseRoleCode = RoleCode.COMMON_USER.getCode();
        TableFilterSql filterSql = tableFilterCompiler.compile(queryDTO);
        IPage<SysUserDO> userPage = sysUserMapper.selectPlatformAdvancedPage(page, queryDTO, baseRoleCode, filterSql);
        return PageSupport.toResult(userPage).map(sysUserAssembler::toVO);
    }

    @Override
    public void updateLoginInfo(Long userId, String loginIp, Instant loginTime) {
        SysUserDO update = new SysUserDO();
        update.setId(userId);
        update.setLastLoginIp(loginIp);
        update.setLastLoginTime(loginTime);
        sysUserMapper.updateById(update);
    }

    @Override
    public boolean updatePreferencesByMerge(Long userId, String patchJson) {
        if (ObjectUtils.isEmpty(userId) || StringUtils.isBlank(patchJson)) {
            return false;
        }
        return sysUserMapper.updatePreferencesByMerge(userId, patchJson) > 0;
    }

    @Override
    public boolean updateProfile(Long userId, String nickname, String realName, Integer gender,
                                 Integer expectedVersion) {
        if (userId == null || expectedVersion == null) {
            return false;
        }
        UpdateConditions<SysUserDO> conditions = UpdateConditions.lambda(SysUserDO.class)
            .eq(SysUserDO::getId, userId)
            .eq(SysUserDO::getVersion, expectedVersion);
        if (nickname != null) {
            conditions.set(SysUserDO::getNickname, nickname);
        }
        if (realName != null) {
            conditions.set(SysUserDO::getRealName, realName);
        }
        if (gender != null) {
            conditions.set(SysUserDO::getGender, gender);
        }
        conditions.setSql("version = version + 1").setUpdateAudit();
        return sysUserMapper.update(null, conditions.build()) == 1;
    }

    @Override
    public boolean incrementVersion(Long userId, Integer expectedVersion) {
        if (userId == null || expectedVersion == null) {
            return false;
        }
        LambdaUpdateWrapper<SysUserDO> wrapper = UpdateConditions.lambda(SysUserDO.class)
            .eq(SysUserDO::getId, userId)
            .eq(SysUserDO::getVersion, expectedVersion)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysUserMapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean incrementVersions(Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return true;
        }
        List<Long> sortedIds = userIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
        for (Long userId : sortedIds) {
            LambdaUpdateWrapper<SysUserDO> wrapper = UpdateConditions.lambda(SysUserDO.class)
                .eq(SysUserDO::getId, userId)
                .setSql("version = version + 1")
                .setUpdateAudit()
                .build();
            if (sysUserMapper.update(null, wrapper) != 1) {
                return false;
            }
        }
        return true;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Override
    public boolean updateSignatureFileId(Long userId, Long signatureFileId, Integer expectedVersion) {
        if (userId == null || expectedVersion == null) {
            return false;
        }
        LambdaUpdateWrapper<SysUserDO> wrapper = UpdateConditions.lambda(SysUserDO.class)
            .eq(SysUserDO::getId, userId)
            .eq(SysUserDO::getVersion, expectedVersion)
            .set(SysUserDO::getSignatureFileId, signatureFileId)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysUserMapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean removePreferences(Long userId) {
        if (ObjectUtils.isEmpty(userId)) {
            return false;
        }
        return sysUserMapper.updatePreferencesToNull(userId) > 0;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public Map<Long, SysUserVO> findVOMapByIds(Collection<Long> ids) {
        return findVOByIds(ids).stream()
            .collect(Collectors.toMap(SysUserVO::getId, Function.identity(), (existing, _) -> existing));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<Long> findActiveWorkspaceMemberIds(Long tenantId, Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        return sysUserMapper.selectActiveWorkspaceMemberIds(tenantId, userIds, RoleCode.COMMON_USER.getCode());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<Long> findSharedAccountIds(Long tenantId, Collection<Long> userIds) {
        if (tenantId == null || ObjectUtils.isEmpty(userIds)) {
            return List.of();
        }
        return sysUserMapper.selectSharedAccountIds(tenantId, userIds, RoleCode.COMMON_USER.getCode());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserContextVO.LeaderCandidate> findActiveWorkspaceMembers(Long tenantId) {
        return sysUserMapper.selectActiveWorkspaceMembers(tenantId, RoleCode.COMMON_USER.getCode());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUserContextVO.LeaderCandidate> findMatchingWorkspaceMembers(Long tenantId, String keyword,
                                                                               Collection<Long> excludeUserIds,
                                                                               int limit) {
        return sysUserMapper.selectMatchingWorkspaceMembers(tenantId, RoleCode.COMMON_USER.getCode(),
            StringUtils.trimToNull(keyword), excludeUserIds, limit);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public List<SysUser> findPasswordExpiringUsers(Instant anchorBefore) {
        if (anchorBefore == null) {
            return List.of();
        }
        // 起算时间与 SysUser#passwordAnchor 同一规则，历史用户没有改密记录时按建号时间计算
        LambdaQueryWrapper<SysUserDO> wrapper = QueryConditions.lambda(SysUserDO.class)
            .eqAlways(SysUserDO::getStatus, CommonStatus.ENABLED.getCode())
            .orderByAsc(SysUserDO::getId)
            .build();
        wrapper.apply("COALESCE(last_password_update_time, created_at) <= {0}", anchorBefore);
        return findEntityList(wrapper);
    }
}
