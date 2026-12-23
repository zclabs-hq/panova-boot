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
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuAssembler;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.MenuCache;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMenuDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysMenuMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 菜单仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Repository
@RequiredArgsConstructor
public class SysMenuRepositoryImpl
    extends AbstractRepositoryImpl<SysMenu, SysMenuVO, SysMenuQueryDTO, SysMenuDO, SysMenuMapper> implements SysMenuRepository {

    private final SysMenuMapper sysMenuMapper;

    private final SysMenuAssembler sysMenuAssembler;

    private final MenuCache menuCache;

    @Override
    protected SysMenuMapper mapper() {
        return sysMenuMapper;
    }

    @Override
    protected SysMenuAssembler assembler() {
        return sysMenuAssembler;
    }

    @Override
    public List<SysMenuVO> findMenusByUserId(Long userId) {
        boolean platformContext = UserContextHolder.session().isPlatform();
        return sysMenuMapper.selectListByUserId(userId, platformContext)
            .stream().map(sysMenuAssembler::toVO).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public Set<Long> findMenuIdsByUserId(Long userId) {
        boolean platformContext = UserContextHolder.session().isPlatform();
        return sysMenuMapper.selectListByUserId(userId, platformContext).stream()
            .map(SysMenuDO::getId).collect(Collectors.toSet());
    }

    /**
     * 查询全量启用菜单，禁用子树自顶向下截断，不做角色授权过滤
     *
     * @return {@link List} 菜单返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private List<SysMenuVO> findAllEnabledMenus() {
        // 缓存的是数据库原始行，每次都转换出新对象；租户显示配置会直接改这些对象，共用对象会使一个租户的显示配置影响其他租户
        return menuCache.getEnabledMenus(sysMenuMapper::selectAllEnabled).stream()
            .map(sysMenuAssembler::toVO).toList();
    }

    @Override
    public List<SysMenuVO> findAll() {
        LambdaQueryWrapper<SysMenuDO> wrapper = QueryConditions.lambda(SysMenuDO.class)
            .orderByAsc(SysMenuDO::getSort).build();
        return findVOList(wrapper);
    }

    @Override
    public List<SysMenuVO> findButtonsByParentId(Long parentId) {
        LambdaQueryWrapper<SysMenuDO> wrapper = QueryConditions.lambda(SysMenuDO.class)
            .eqAlways(SysMenuDO::getParentId, parentId).eqAlways(SysMenuDO::getType, MenuType.BUTTON.getCode())
            .orderByAsc(SysMenuDO::getSort).build();
        return findVOList(wrapper);
    }

    @Override
    public RPage<SysMenuVO> findPage(SysMenuQueryDTO queryDTO) {
        LambdaQueryWrapper<SysMenuDO> wrapper = QueryConditions.lambda(SysMenuDO.class)
            .like(SysMenuDO::getName, queryDTO.getName()).eq(SysMenuDO::getType, queryDTO.getType())
            .eq(SysMenuDO::getStatus, queryDTO.getStatus()).orderByAsc(SysMenuDO::getSort).build();
        return findPage(queryDTO, wrapper);
    }

    @Override
    public List<SysMenuVO> findAllByDomain(Integer domain) {
        // menu_domains 以 JSON 字符串存储，域成员判定在内存完成（菜单量小），先按 sort 取全量（含禁用），再过滤可用域包含该域的菜单
        LambdaQueryWrapper<SysMenuDO> wrapper = QueryConditions.lambda(SysMenuDO.class)
            .orderByAsc(SysMenuDO::getSort).build();
        return findVOList(wrapper).stream()
            .filter(menu -> menu.getDomains() != null && menu.getDomains().contains(domain)).toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public Set<Long> findAssignableIdsByDomain(Integer domain) {
        return findAllByDomain(domain).stream().map(SysMenuVO::getId).collect(Collectors.toSet());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public Set<Long> findNonDirectoryIdsByDomain(Integer domain) {
        return findAllByDomain(domain).stream()
            .filter(menu -> !MenuType.DIRECTORY.matches(menu.getType()))
            .map(SysMenuVO::getId)
            .collect(Collectors.toSet());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public Map<Long, Integer> findAssignableVisibilityByDomain(Integer domain) {
        return findAllByDomain(domain).stream()
            .collect(Collectors.toMap(SysMenuVO::getId,
                menu -> Objects.requireNonNullElse(menu.getVisible(), FlagUtils.toValue(true)),
                (first, _) -> first));
    }

    @Override
    public List<SysMenuVO> findEnabledByDomain(Integer domain) {
        // 复用启用菜单查询，再在内存按可用域过滤，menu_domains 以 JSON 字符串保存，成员判定不便在 SQL 内完成，菜单量小可接受
        return findAllEnabledMenus().stream()
            .filter(menu -> menu.getDomains() != null && menu.getDomains().contains(domain)).toList();
    }

}
