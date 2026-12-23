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
import cn.zclabs.panova.modules.system.api.enums.AnnouncementStatus;
import cn.zclabs.panova.modules.system.application.dto.announcement.SysAnnouncementQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementVO;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;

import java.time.Instant;
import java.util.List;

/**
 * 公告仓储；表不追加统一租户条件，按工作区的查询由各方法显式限定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public interface SysAnnouncementRepository {

    /**
     * 新增公告
     *
     * @param announcement 公告
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    void save(SysAnnouncement announcement);

    /**
     * 按 ID 查询指定工作区自己的公告
     *
     * @param tenantId 工作区，平台为空
     * @param id       公告 ID
     * @return {@link SysAnnouncement} 公告，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    SysAnnouncement findById(Long tenantId, Long id);

    /**
     * 按 ID 查询指定工作区自己的公告视图
     *
     * @param tenantId 工作区，平台为空
     * @param id       公告 ID
     * @return {@link SysAnnouncementVO} 公告，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    SysAnnouncementVO findVOById(Long tenantId, Long id);

    /**
     * 按 ID 查询公告，不限定工作区；只用于后台任务和已校验过工作区的场合
     *
     * @param id 公告 ID
     * @return {@link SysAnnouncement} 公告，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    SysAnnouncement findAnyById(Long id);

    /**
     * 分页查询指定工作区自己的公告
     *
     * @param tenantId 工作区，平台为空
     * @param queryDTO 查询条件
     * @return {@link RPage} 公告
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    RPage<SysAnnouncementVO> findPage(Long tenantId, SysAnnouncementQueryDTO queryDTO);

    /**
     * 查询工作区内当前对外可见的公告：本工作区发布的公告，以及租户工作区收到的平台公告
     * 只按状态、发布时间、过期时间和投放租户筛选，人员范围由服务判断；不含正文
     *
     * @param tenantId 工作区，平台为空
     * @param now      当前时间
     * @return {@link List} 候选公告，按发布时间倒序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysAnnouncement> findLiveInWorkspace(Long tenantId, Instant now);

    /**
     * 按 ID 查询工作区内当前对外可见的一条公告，筛选条件与 {@link #findLiveInWorkspace} 相同，含正文
     *
     * @param tenantId 工作区，平台为空
     * @param id       公告 ID
     * @param now      当前时间
     * @return {@link SysAnnouncement} 公告，不可见时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    SysAnnouncement findLiveInWorkspaceById(Long tenantId, Long id, Instant now);

    /**
     * 按版本号更新公告，调用方须先读出完整公告再修改
     *
     * @param announcement 公告
     * @return {@code boolean} 版本一致并更新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    boolean update(SysAnnouncement announcement);

    /**
     * 按来源状态、工作区与乐观锁版本将草稿转为预约状态
     *
     * @param tenantId        工作区，平台为空
     * @param id              公告 ID
     * @param expectedVersion 预期版本号
     * @return {@code boolean} 更新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateScheduleDraft(Long tenantId, Long id, Integer expectedVersion);

    /**
     * 按来源状态、工作区与乐观锁版本推进公告为已发布
     *
     * @param announcement    公告（含编号、发布时间、消息 ID）
     * @param expectedStatus  预期来源状态（草稿或预约）
     * @param expectedVersion 预期版本号
     * @return {@code boolean} 更新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updatePublished(SysAnnouncement announcement, AnnouncementStatus expectedStatus, Integer expectedVersion);

    /**
     * 按来源状态、工作区与乐观锁版本取消预约并回到草稿
     *
     * @param tenantId        工作区，平台为空
     * @param id              公告 ID
     * @param expectedVersion 预期版本号
     * @return {@code boolean} 更新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateCancelSchedule(Long tenantId, Long id, Integer expectedVersion);

    /**
     * 按来源状态、工作区与乐观锁版本撤回已发布公告
     *
     * @param tenantId        工作区，平台为空
     * @param id              公告 ID
     * @param reason          撤回原因
     * @param withdrawnAt     撤回时间
     * @param expectedVersion 预期版本号
     * @return {@code boolean} 更新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateWithdraw(Long tenantId, Long id, String reason, Instant withdrawnAt, Integer expectedVersion);

    /**
     * 按来源状态、工作区与乐观锁版本将到期未发的预约公告标记为已过期
     *
     * @param tenantId        工作区，平台为空
     * @param id              公告 ID
     * @param expectedVersion 预期版本号
     * @return {@code boolean} 更新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updateExpiredById(Long tenantId, Long id, Integer expectedVersion);

    /**
     * 按来源状态、工作区与乐观锁版本记录预约发布错误
     *
     * @param tenantId        工作区，平台为空
     * @param id              公告 ID
     * @param error           错误说明
     * @param expectedVersion 预期版本号
     * @return {@code boolean} 更新成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean updatePublishError(Long tenantId, Long id, String error, Integer expectedVersion);

    /**
     * 按来源状态（草稿）、工作区与乐观锁版本逻辑删除公告
     *
     * @param tenantId        工作区，平台为空
     * @param id              公告 ID
     * @param expectedVersion 预期版本号
     * @return {@code boolean} 删除恰好一行时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    boolean removeDraft(Long tenantId, Long id, Integer expectedVersion);

    /**
     * 查询到点待发布的预约公告
     *
     * @param limit 最多条数
     * @return {@link List} 只含 ID 和所属租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    List<SysAnnouncement> findDuePublish(int limit);

    /**
     * 把到达过期时间的已发布公告标记为已过期
     *
     * @return {@code int} 更新条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    int updateExpired();

    /**
     * 按工作区查询单条已逻辑删除的公告，供回收站恢复前校验
     *
     * @param tenantId 工作区，平台为空
     * @param id       公告 ID
     * @return {@link SysAnnouncement} 已删除公告，不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    SysAnnouncement findDeletedById(Long tenantId, Long id);

    /**
     * 按工作区恢复单条已逻辑删除的公告
     *
     * @param tenantId      工作区，平台为空
     * @param id            公告 ID
     * @param updatedAt     恢复时间
     * @param updatedBy     恢复人 ID
     * @param updatedByName 恢复人名称
     * @return {@code boolean} 恢复成功返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    boolean restoreDeleted(Long tenantId, Long id, Instant updatedAt, Long updatedBy, String updatedByName);

    /**
     * 按工作区物理删除单条已逻辑删除的公告
     *
     * @param tenantId 工作区，平台为空
     * @param id       公告 ID
     * @return {@code boolean} 实际删除行时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    boolean purgeDeleted(Long tenantId, Long id);
}
