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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 系统用户仓储接口，定义用户的持久化操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysUserRepository extends Repository<SysUser, SysUserVO, SysUserQueryDTO, Long> {

    /**
     * 按 ID 查询展示数据映射，重复 ID 保留首条
     *
     * @param ids ID 集合
     * @return {@link Map} ID 到展示数据的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Map<Long, SysUserVO> findVOMapByIds(Collection<Long> ids);

    /**
     * 根据关键字模糊匹配用户，返回命中的用户ID集合
     *
     * @param keyword 关键字（账号 / 真实姓名 / 昵称）
     * @return {@link List} 命中的用户ID集合；关键字为空或无命中返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findIdsByKeyword(String keyword);

    /**
     * 分页查询持有平台角色的用户
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 平台用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    RPage<SysUserVO> findPlatformPage(SysPlatformUserQueryDTO queryDTO);

    /**
     * 更新用户登录信息（最后登录IP、最后登录时间）
     *
     * @param userId    用户 ID
     * @param loginIp   登录 IP
     * @param loginTime 登录时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    void updateLoginInfo(Long userId, String loginIp, Instant loginTime);

    /**
     * 把本次改过的偏好字段合并进 {@code sys_user.preferences}（数据库里一条语句做完，并发提交按字段后写覆盖）
     *
     * @param userId    用户 ID
     * @param patchJson 仅含本次变更字段的 JSON 字符串
     * @return {@code boolean} 是否更新成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    boolean updatePreferencesByMerge(Long userId, String patchJson);

    /**
     * 清空个人偏好覆盖，恢复完全继承租户/平台默认
     *
     * @param userId 用户 ID
     * @return {@code boolean} 是否更新成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    boolean removePreferences(Long userId);

    /**
     * 在给定用户中筛出仍是工作区有效成员的 ID：用户已启用，且租户工作区的成员关系已启用，
     * 或平台工作区持有平台角色
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userIds  待筛选的用户 ID
     * @return {@link List} 仍有效的用户 ID；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findActiveWorkspaceMemberIds(Long tenantId, Collection<Long> userIds);

    /**
     * 在给定用户中筛出相对指定租户的共享账号：还加入了其他租户，或持有平台角色
     *
     * @param tenantId 当前租户 ID
     * @param userIds  待筛选的用户 ID
     * @return {@link List} 共享账号的用户 ID；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findSharedAccountIds(Long tenantId, Collection<Long> userIds);

    /**
     * 查询工作区全部有效成员
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @return {@link List} 有效成员，按账号排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.LeaderCandidate> findActiveWorkspaceMembers(Long tenantId);

    /**
     * 按关键字搜索工作区有效成员，供选人下拉使用
     *
     * @param tenantId       租户 ID；平台工作区为 null
     * @param keyword        姓名或账号关键字，不区分大小写；为空白时不过滤
     * @param excludeUserIds 排除的用户 ID，可为空
     * @param limit          最多返回的条数
     * @return {@link List} 有效成员，按账号排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.LeaderCandidate> findMatchingWorkspaceMembers(Long tenantId, String keyword,
                                                                        Collection<Long> excludeUserIds, int limit);

    /**
     * 查询进入密码提醒窗口的启用用户，未改密时以建号时间起算
     * 时间上限由密码策略计算，与 {@link SysUser#passwordAnchor()} 一致
     *
     * @param anchorBefore 起算时间上限
     * @return {@link List} 用户，按 ID 升序；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUser> findPasswordExpiringUsers(Instant anchorBefore);

    /**
     * 按用户 ID 和预期版本号定向更新昵称、真实姓名和性别并递增版本号，不改动密码、账号和状态
     *
     * @param userId          用户 ID
     * @param nickname        新昵称，空则保持不变
     * @param realName        新真实姓名，空则保持不变
     * @param gender          新性别，空则保持不变
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateProfile(Long userId, String nickname, String realName, Integer gender, Integer expectedVersion);

    /**
     * 按用户 ID 和预期版本号原子递增版本号与更新审计字段
     *
     * @param userId          用户 ID
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersion(Long userId, Integer expectedVersion);

    /**
     * 按用户 ID 升序去重递增版本号与更新审计字段，供平台角色绑定命令及主组织/主岗位切换使用
     *
     * @param userIds 用户 ID 集合
     * @return {@code boolean} 所有目标行均更新成功时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersions(Collection<Long> userIds);

    /**
     * 按预期版本号改写用户当前的手写签名，只改签名列、版本与更新审计字段；旧签名文件保留
     *
     * @param userId          用户 ID
     * @param signatureFileId 新签名的文件 ID，为空表示删除签名
     * @param expectedVersion 预期账号乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    boolean updateSignatureFileId(Long userId, Long signatureFileId, Integer expectedVersion);
}
