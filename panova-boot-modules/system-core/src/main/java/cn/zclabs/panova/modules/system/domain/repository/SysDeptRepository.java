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
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 部门仓储接口，定义部门的持久化操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysDeptRepository extends Repository<SysDept, SysDeptVO, SysDeptQueryDTO, Long> {

    /**
     * 查询部门树
     *
     * @param queryDTO 查询条件
     * @return {@link List} 部门树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysDeptTreeVO> findTree(SysDeptQueryDTO queryDTO);

    /**
     * 按条件查询部门的平铺列表，顺序与部门树相同
     *
     * @param queryDTO 查询条件
     * @return {@link List} 部门，按排序号和创建时间排列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysDeptVO> findList(SysDeptQueryDTO queryDTO);

    /**
     * 判断部门编码是否在组织内存在
     *
     * @param orgId      组织ID
     * @param code       部门编码
     * @param excludedId 排除的部门 ID
     * @return {@code boolean} true 表示存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsByOrgIdAndCode(Long orgId, String code, Long excludedId);

    /**
     * 判断给定部门集合中是否有任意一个存在子部门
     * <p>
     * 供批量删除前置校验使用，用一次查询替代按 ID 逐个调用 {@code existsChild}
     *
     * @param parentIds 待校验的部门ID集合
     * @return {@code boolean} true 表示集合中至少有一个部门存在子部门
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsChildByParentIds(Collection<Long> parentIds);

    /**
     * 判断给定部门集合中是否有任意一个已被用户引用
     * <p>
     * 供批量删除前置校验使用，用一次查询替代按 ID 逐个调用 {@code existsUserReference}
     *
     * @param deptIds 待校验的部门ID集合
     * @return {@code boolean} true 表示集合中至少有一个部门已被用户引用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsUserReferenceByDeptIds(Collection<Long> deptIds);

    /**
     * 判断给定组织集合下是否存在部门
     * <p>
     * 仅用于组织删除前的引用检查，因此只判断存在性，不加载部门明细
     *
     * @param orgIds 组织ID集合
     * @return {@code boolean} true 表示至少有一个组织下挂有部门
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsByOrgIds(Collection<Long> orgIds);

    /**
     * 在当前租户启用部门里展开子树；外租户 ID 不会命中
     *
     * @param rootIds         起点
     * @param includeSelf     是否包含起点自己
     * @param includeChildren 是否包含下级
     * @return {@link Set} 当前租户内有效部门 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Set<Long> findEnabledSubtreeIds(Collection<Long> rootIds, boolean includeSelf, boolean includeChildren);

    /**
     * 返回当前租户内指定状态的各层下级部门 ID，不含起点；停用或启用时据此一并处理下级
     *
     * @param rootId 起点部门 ID
     * @param status 要查找的状态
     * @return {@link Set} 下级部门 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Set<Long> findDescendantIdsByStatus(Long rootId, CommonStatus status);

    /**
     * 在当前租户内展开起点及全部后代部门 ID，不限启用状态；供结构变更后缓存失效使用
     *
     * @param rootIds 起点部门 ID
     * @return {@link Set} 当前租户内自身及后代部门 ID；空入参时返回空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Set<Long> findSelfAndDescendantIds(Collection<Long> rootIds);

    /**
     * 加载起点自身及全部后代部门实体；供父级变更时重算子树 ancestors/level 使用
     *
     * @param rootIds 起点部门 ID
     * @return {@link List} 自身及后代部门实体；空入参时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysDept> findSelfAndDescendants(Collection<Long> rootIds);

    /**
     * 更新子树节点的 ancestors/level；每条更新都要通过乐观锁校验
     *
     * @param nodes 已重算路径的下级部门
     * @return {@code boolean} 全部节点更新成功时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean updateSubtreePaths(Collection<SysDept> nodes);

    /**
     * 统计当前租户内、启用且 ID 命中的部门数量；供数据范围保存校验使用
     *
     * @param ids 部门 ID 集合
     * @return {@code int} 命中的启用部门数；空入参时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int countEnabledByIds(Collection<Long> ids);

    /**
     * 返回给定组织下指定状态的部门 ID，组织停用或启用时据此一并处理其中的部门
     *
     * @param orgIds 组织 ID 集合
     * @param status 要查找的状态
     * @return {@link Set} 部门 ID；空入参时返回空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Set<Long> findIdsByOrgIds(Collection<Long> orgIds, CommonStatus status);

    /**
     * 把给定部门改为目标状态，已是该状态的跳过；改动行的版本号加一，同时在编辑这些部门的请求保存时会因版本冲突失败
     *
     * @param ids    部门 ID 集合
     * @param status 目标状态
     * @return {@code int} 实际变更的行数；空入参时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int updateStatus(Collection<Long> ids, CommonStatus status);

    /**
     * 在指定工作区内筛出启用的部门 ID；平台工作区不会自动加租户条件，因此按租户 ID 显式过滤
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param ids      待筛选的部门 ID
     * @return {@link List} 属于该工作区且启用的部门 ID；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findEnabledIdsByWorkspace(Long tenantId, Collection<Long> ids);

    /**
     * 返回当前租户内 ID 命中的部门所属组织，不区分启用状态；供用户部门绑定校验存在性和组织归属
     *
     * @param ids 部门 ID 集合
     * @return {@link Map} 部门 ID 到组织 ID 的映射；不存在的部门不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Map<Long, Long> findOrgIdMapByIds(Collection<Long> ids);

    /**
     * 判断部门是否启用且隶属指定组织
     *
     * @param id    部门 ID
     * @param orgId 组织 ID
     * @return {@code boolean} 部门存在、启用且隶属该组织时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsEnabledByIdAndOrgId(Long id, Long orgId);

    /**
     * 返回当前租户内 ID 命中的部门名称，不区分启用状态
     *
     * @param tenantId 工作区的租户 ID，平台工作区为空
     * @param ids      部门 ID 集合
     * @return {@link Map} 部门 ID 到名称的映射；不存在的部门不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Map<Long, String> findNameMapByIds(Long tenantId, Collection<Long> ids);

    /**
     * 返回当前租户内部门的编码，不区分启用状态
     *
     * @param id 部门 ID
     * @return {@link String} 部门编码；入参为空或部门不存在时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    String findCodeById(Long id);

    /**
     * 按部门主键、工作区和预期版本号原子递增部门版本号与更新审计字段
     *
     * @param deptId          部门 ID
     * @param tenantId        工作区租户 ID，平台工作区传 {@code null}
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersion(Long deptId, Long tenantId, Integer expectedVersion);

    /**
     * 按部门主键升序去重递增版本号与更新审计字段，用于岗位删除级联清理部门岗位关联
     *
     * @param deptIds  部门 ID 集合
     * @param tenantId 工作区租户 ID，平台工作区传 {@code null}
     * @return {@code boolean} 所有目标行均更新成功时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersions(Collection<Long> deptIds, Long tenantId);

    /**
     * 返回部门的上级部门 ID，顶级部门和不存在的部门不在结果中
     *
     * @param ids 部门 ID 集合
     * @return {@link Map} 部门 ID 到上级部门 ID 的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Map<Long, Long> findParentIdMapByIds(Collection<Long> ids);
}
