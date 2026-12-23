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

package cn.zclabs.panova.modules.system.domain.repository;

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgVO;
import cn.zclabs.panova.modules.system.domain.entity.SysOrg;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 组织仓储接口，定义组织的持久化操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysOrgRepository extends Repository<SysOrg, SysOrgVO, SysOrgQueryDTO, Long> {

    /**
     * 查询组织树
     *
     * @param queryDTO 查询条件
     * @return {@link List} 组织树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysOrgTreeVO> findTree(SysOrgQueryDTO queryDTO);

    /**
     * 判断组织编码是否存在
     *
     * @param code       组织编码
     * @param excludedId 排除的组织 ID
     * @return {@code boolean} true 表示存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsByCode(String code, Long excludedId);

    /**
     * 判断给定组织集合中是否有任意一个存在下级组织
     * <p>
     * 供批量删除前置校验使用，用一次查询替代按 ID 逐个调用 {@code existsChild}
     *
     * @param parentIds 待校验的组织ID集合
     * @return {@code boolean} true 表示集合中至少有一个组织存在下级组织
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsChildByParentIds(Collection<Long> parentIds);

    /**
     * 判断给定组织集合中是否有任意一个已被用户引用
     * <p>
     * 供批量删除前置校验使用，用一次查询替代按 ID 逐个调用 {@code existsUserReference}
     *
     * @param orgIds 待校验的组织ID集合
     * @return {@code boolean} true 表示集合中至少有一个组织已被用户引用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsUserReferenceByOrgIds(Collection<Long> orgIds);

    /**
     * 在当前租户启用组织里展开子树；外租户 ID 不会命中
     *
     * @param rootIds         起点
     * @param includeSelf     是否包含起点自己
     * @param includeChildren 是否包含下级
     * @return {@link Set} 当前租户内有效组织 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Set<Long> findEnabledSubtreeIds(Collection<Long> rootIds, boolean includeSelf, boolean includeChildren);

    /**
     * 返回当前租户内指定状态的各层下级组织 ID，不含起点；停用或启用时据此一并处理下级
     *
     * @param rootId 起点组织 ID
     * @param status 要查找的状态
     * @return {@link Set} 下级组织 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Set<Long> findDescendantIdsByStatus(Long rootId, CommonStatus status);

    /**
     * 在当前租户内展开起点及全部下级组织 ID，不限启用状态；供结构变更后缓存失效使用
     *
     * @param rootIds 起点组织 ID
     * @return {@link Set} 当前租户内自身及下级组织 ID；空入参时返回空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Set<Long> findSelfAndDescendantIds(Collection<Long> rootIds);

    /**
     * 加载起点自身及全部下级组织实体；供父级变更时重算子树 ancestors/level 使用
     *
     * @param rootIds 起点组织 ID
     * @return {@link List} 自身及下级组织实体；空入参时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysOrg> findSelfAndDescendants(Collection<Long> rootIds);

    /**
     * 更新子树节点的 ancestors/level；每条更新都要通过乐观锁校验
     *
     * @param nodes 已重算路径的下级组织（不含或不含当前移动节点均可，由调用方决定）
     * @return {@code boolean} 全部节点更新成功时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean updateSubtreePaths(Collection<SysOrg> nodes);

    /**
     * 统计当前租户内、启用且 ID 命中的组织数量；供数据范围保存校验使用
     *
     * @param ids 组织 ID 集合
     * @return {@code int} 命中的启用组织数；空入参时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int countEnabledByIds(Collection<Long> ids);

    /**
     * 把给定组织改为目标状态，已是该状态的跳过；改动行的版本号加一，同时在编辑这些组织的请求保存时会因版本冲突失败
     *
     * @param ids    组织 ID 集合
     * @param status 目标状态
     * @return {@code int} 实际变更的行数；空入参时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int updateStatus(Collection<Long> ids, CommonStatus status);

    /**
     * 在指定工作区内筛出启用的组织 ID；平台工作区不会自动加租户条件，因此按租户 ID 显式过滤
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param ids      待筛选的组织 ID
     * @return {@link List} 属于该工作区且启用的组织 ID；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findEnabledIdsByWorkspace(Long tenantId, Collection<Long> ids);

    /**
     * 统计当前租户内 ID 命中的组织数量，不区分启用状态；供用户组织绑定校验存在性
     *
     * @param ids 组织 ID 集合
     * @return {@code int} 命中的组织数；空入参时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int countByIds(Collection<Long> ids);

    /**
     * 返回当前租户内组织的编码，不区分启用状态
     *
     * @param id 组织 ID
     * @return {@link String} 组织编码；入参为空或组织不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    String findCodeById(Long id);

    /**
     * 返回当前工作区内 ID 命中的组织名称，不区分启用状态，供审批记录这类历史内容显示
     *
     * @param tenantId 工作区的租户 ID，平台工作区为空
     * @param ids      组织 ID 集合
     * @return {@link Map} 组织 ID 到名称的映射；不存在的组织不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Map<Long, String> findNameMapByIds(Long tenantId, Collection<Long> ids);
}
