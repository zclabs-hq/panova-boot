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

package cn.zclabs.panova.modules.system.infrastructure.persistence.mapper;

import cn.zclabs.panova.infrastructure.tablefilter.TableFilterSql;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 系统用户 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUserDO> {

    /**
     * 分页查询用户列表
     * <p>
     * 该查询只应用已经校验的筛选结果，不再声明表格身份
     *
     * @param page      分页参数
     * @param queryDTO  左侧组织树确定的页面范围
     * @param tenantId  当前租户 ID，用于显式限定本租户成员，停用成员也返回并带出成员状态
     * @param filterSql 已校验的筛选、排序与表格身份
     * @return {@link IPage} 用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    IPage<SysUserDO> selectAdvancedPage(IPage<SysUserDO> page, @Param("query") SysUserQueryDTO queryDTO,
                                        @Param("tenantId") Long tenantId,
                                        @Param("filterSql") TableFilterSql filterSql);

    /**
     * 分页查询持有平台角色的用户
     *
     * @param page         分页参数
     * @param queryDTO     查询条件
     * @param baseRoleCode 需排除的基础角色编码（{@code COMMON_USER}），排除后仅特权平台角色参与平台/租户身份判定
     * @param filterSql    已校验的筛选、排序与表格身份
     * @return {@link IPage} 平台用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    IPage<SysUserDO> selectPlatformAdvancedPage(IPage<SysUserDO> page,
                                                @Param("query") SysPlatformUserQueryDTO queryDTO,
                                                @Param("baseRoleCode") String baseRoleCode,
                                                @Param("filterSql") TableFilterSql filterSql);

    /**
     * 在单条 UPDATE 行锁内按字段合并个人偏好，不更新 version 和 updated_by，仅更新 updated_at
     *
     * @param id        用户 ID
     * @param patchJson 仅含本次变更字段的 JSON 字符串
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int updatePreferencesByMerge(@Param("id") Long id, @Param("patchJson") String patchJson);

    /**
     * 清空个人偏好覆盖列，恢复完全继承租户/平台默认
     *
     * @param id 用户 ID
     * @return {@code int} 受影响行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int updatePreferencesToNull(@Param("id") Long id);

    /**
     * 在给定用户中筛出仍是工作区有效成员的 ID；租户工作区看租户成员关系，平台工作区看平台角色
     *
     * @param tenantId     租户 ID；平台工作区为 null
     * @param userIds      待筛选的用户 ID，不能为空
     * @param baseRoleCode 需排除的基础角色编码（{@code COMMON_USER}），仅平台工作区使用
     * @return {@link List} 仍有效的用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> selectActiveWorkspaceMemberIds(@Param("tenantId") Long tenantId,
                                              @Param("userIds") Collection<Long> userIds,
                                              @Param("baseRoleCode") String baseRoleCode);

    /**
     * 查询工作区全部有效成员，供直属上级候选使用
     *
     * @param tenantId     租户 ID；平台工作区为 null
     * @param baseRoleCode 需排除的基础角色编码（{@code COMMON_USER}），仅平台工作区使用
     * @return {@link List} 有效成员，按账号排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.LeaderCandidate> selectActiveWorkspaceMembers(@Param("tenantId") Long tenantId,
                                                                        @Param("baseRoleCode") String baseRoleCode);

    /**
     * 按关键字搜索工作区有效成员，排除名单中的用户，最多返回 {@code limit} 条
     *
     * @param tenantId       租户 ID；平台工作区为 null
     * @param baseRoleCode   需排除的基础角色编码（{@code COMMON_USER}），仅平台工作区使用
     * @param keyword        姓名或账号关键字，已去掉首尾空白，不区分大小写；为空时不过滤
     * @param excludeUserIds 排除的用户 ID，可为空
     * @param limit          最多返回的条数
     * @return {@link List} 有效成员，按账号排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.LeaderCandidate> selectMatchingWorkspaceMembers(@Param("tenantId") Long tenantId,
                                                                          @Param("baseRoleCode") String baseRoleCode,
                                                                          @Param("keyword") String keyword,
                                                                          @Param("excludeUserIds") Collection<Long> excludeUserIds,
                                                                          @Param("limit") int limit);

    /**
     * 筛选已加入其他租户或持有平台角色的共享账号，跳过租户拦截并由 SQL 限定范围
     *
     * @param tenantId     当前租户 ID
     * @param userIds      待筛选的用户 ID，不能为空
     * @param baseRoleCode 需排除的基础角色编码（{@code COMMON_USER}）
     * @return {@link List} 共享账号的用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @InterceptorIgnore(tenantLine = "true")
    List<Long> selectSharedAccountIds(@Param("tenantId") Long tenantId,
                                      @Param("userIds") Collection<Long> userIds,
                                      @Param("baseRoleCode") String baseRoleCode);
}
