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

package cn.zclabs.panova.modules.system.api.org;

import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.modules.system.api.org.dto.DeptOptionDTO;
import cn.zclabs.panova.modules.system.api.org.dto.MemberOptionDTO;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 其他模块校验组织和部门归属，读取人员、组织、部门等名称和选人选项时使用，不必直接访问 {@code system-core} 仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
public interface SysOrgAffiliationApi {

    /**
     * 校验部门属于指定组织，且两者都在当前租户内并已启用
     *
     * @param orgId  组织 ID
     * @param deptId 部门 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-05
     */
    void assertDeptInOrg(Long orgId, Long deptId);

    /**
     * 在当前租户的启用组织中展开根节点，停用、删除和其他租户的组织不返回
     * <p>
     * 停用组织时其启用的下级须一并停用，所以停用节点之下不会再有启用的组织
     *
     * @param rootIds         根组织 ID
     * @param includeChildren 是否包含各级下级
     * @return {@link Set} 启用的组织 ID；入参为空或全部失效时为空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-11-07
     */
    Set<Long> expandEnabledOrgIds(Collection<Long> rootIds, boolean includeChildren);

    /**
     * 统计当前租户内 ID 命中的组织数量，不区分启用状态，供保存组织授权时校验存在性
     *
     * @param orgIds 组织 ID
     * @return {@code int} 命中的组织数；入参为空时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-11-07
     */
    int countOrgs(Collection<Long> orgIds);

    /**
     * 按 ID 取当前租户内的组织名称，不区分启用状态
     *
     * @param orgIds 组织 ID
     * @return {@link Map} 组织 ID 到名称的映射；不存在的组织不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-01
     */
    Map<Long, String> mapOrgNames(Collection<Long> orgIds);

    /**
     * 按 ID 取当前租户内的部门名称，不区分启用状态
     *
     * @param deptIds 部门 ID
     * @return {@link Map} 部门 ID 到名称的映射；不存在的部门不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-01
     */
    Map<Long, String> mapDeptNames(Collection<Long> deptIds);

    /**
     * 按用户 ID 取展示名称，真实姓名为空时依次取昵称、账号；已停用或已离开工作区的用户仍返回，已删除的不返回
     *
     * @param userIds 用户 ID，忽略其中的空值
     * @return {@link Map} 用户 ID 到名称的映射；入参为空或没有命中时为空映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-01
     */
    Map<Long, String> mapDisplayNames(Collection<Long> userIds);

    /**
     * 按用户 ID 取当前主岗位的名称，供审批记录显示办理人的岗位
     * <p>
     * 先取主部门下的主岗位，没有时按部门 ID 取其他部门的第一个主岗位
     *
     * @param userIds 用户 ID，忽略其中的空值
     * @return {@link Map} 用户 ID 到岗位名称的映射；没有主岗位的用户不在映射中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-01
     */
    Map<Long, String> mapPrimaryPositionNames(Collection<Long> userIds);

    /**
     * 按规则类型取角色、岗位、部门或组织的名称，供审批进度图显示规则；不区分启用状态，已删除的不返回
     * <p>
     * 用户名称用 {@link #mapDisplayNames}，不引用 ID 的规则类型返回空映射
     *
     * @param type 规则类型
     * @param ids  引用的 ID
     * @return {@link Map} ID 到名称的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-01
     */
    Map<Long, String> mapReferenceNames(ReceiverRuleType type, Collection<Long> ids);

    /**
     * 按关键字查询当前工作区的有效成员，用于选人列表；姓名或账号包含关键字即命中，不区分大小写，按账号排序
     *
     * @param keyword        关键字；为空时不过滤
     * @param excludeUserIds 不出现在结果中的用户
     * @param limit          最多返回的条数
     * @return {@link List} 成员选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-01
     */
    List<MemberOptionDTO> listMemberOptions(String keyword, Collection<Long> excludeUserIds, int limit);

    /**
     * 当前工作区的启用部门，按排序号排列，供选部门列表使用
     *
     * @return {@link List} 部门选项；上级已停用的部门作为顶级节点返回
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-01
     */
    List<DeptOptionDTO> listDeptOptions();
}
