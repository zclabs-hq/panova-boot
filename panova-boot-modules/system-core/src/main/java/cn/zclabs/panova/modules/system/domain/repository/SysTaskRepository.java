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

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskMineQueryDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import cn.zclabs.panova.modules.system.domain.model.MonitorTaskQueueSummary;

import java.time.Instant;
import java.util.List;

/**
 * 后台任务的登记、状态流转与清理；进行中的写入都带状态条件，写不到行表示任务已被取消或已结束
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
public interface SysTaskRepository {

    /**
     * 登记任务并回填主键
     *
     * @param task 待登记的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    void save(SysTask task);

    /**
     * 读取未清除的任务；租户身份下只能读到本租户的任务
     *
     * @param id 任务 ID
     * @return {@link SysTask} 任务；不存在或已清除时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    SysTask findById(Long id);

    /**
     * 分页读取用户在一个工作区内未清除的任务，进行中的在前；已结束的只列起始时间之后创建的
     *
     * @param tenantId 工作区租户，平台为 null
     * @param ownerId  发起人 ID
     * @param since    已结束任务的起始创建时间
     * @param page     分页参数
     * @return {@link RPage} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    RPage<SysTask> findOwnerPage(Long tenantId, Long ownerId, Instant since, PageQuery page);

    /**
     * 按筛选条件分页读取用户在一个工作区内未清除的任务
     *
     * @param tenantId 工作区租户，平台为 null
     * @param ownerId  发起人 ID
     * @param since    已结束任务的起始创建时间，查全部历史时为 null
     * @param query    筛选与分页参数
     * @param types    过滤的任务类型键清单，为空时不按类型过滤
     * @return {@link RPage} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    RPage<SysTask> findOwnerPage(Long tenantId, Long ownerId, Instant since, SysTaskMineQueryDTO query,
                                 List<String> types);

    /**
     * 统计用户在一个工作区内某类进行中的任务
     *
     * @param tenantId 工作区租户，平台为 null
     * @param ownerId  发起人 ID
     * @param type     任务类型键
     * @return {@code long} 等待或进行中的任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    long countActive(Long tenantId, Long ownerId, String type);

    /**
     * 统计用户在一个工作区内全部类型进行中的任务
     *
     * @param tenantId 工作区租户，平台为 null
     * @param ownerId  发起人 ID
     * @return {@code long} 等待或进行中的任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    long countOwnerActive(Long tenantId, Long ownerId);

    /**
     * 等待中的任务改为进行中
     *
     * @param id  任务 ID
     * @param now 开始时刻，同时作为首次心跳
     * @return {@code boolean} 抢到执行权时为 true，任务已取消或已开始时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    boolean start(Long id, Instant now);

    /**
     * 写入进度计数并刷新心跳
     *
     * @param id        任务 ID
     * @param succeeded 成功数
     * @param failed    失败数
     * @param now       心跳时刻
     * @return {@code boolean} 任务仍在进行时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    boolean updateProgress(Long id, int succeeded, int failed, Instant now);

    /**
     * 刷新心跳；指定发起人时只更新其本人的任务
     *
     * @param id      任务 ID
     * @param ownerId 发起人 ID，后台执行时为 null
     * @param now     心跳时刻
     * @return {@code boolean} 任务仍在进行时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    boolean touchHeartbeat(Long id, Long ownerId, Instant now);

    /**
     * 结束进行中的任务，写入状态、计数、结果、结果文件、失败原因、结束时间和到期时间
     *
     * @param task 带结束信息的任务
     * @return {@code boolean} 任务仍在进行并已结束时为 true，已被取消或判为中断时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    boolean finish(SysTask task);

    /**
     * 取消发起人自己进行中的任务
     *
     * @param id       任务 ID
     * @param ownerId  发起人 ID
     * @param userName 操作人名称
     * @param now      取消时刻
     * @return {@code boolean} 已取消时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    boolean cancel(Long id, Long ownerId, String userName, Instant now);

    /**
     * 清除发起人自己已结束的任务，进行中的任务不受影响
     *
     * @param ids      任务 ID
     * @param ownerId  发起人 ID
     * @param userName 操作人名称
     * @param now      清除时刻
     * @return {@code int} 清除的任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    int clear(List<Long> ids, Long ownerId, String userName, Instant now);

    /**
     * 把没有心跳的进行中任务和迟迟未开始的等待任务改为失败，不受租户限制
     *
     * @param threshold 早于此时刻视为中断
     * @param errorCode 中断原因的 i18n 键
     * @param now       结束时刻
     * @return {@link List} 改为失败的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-29
     */
    List<SysTask> failInterrupted(Instant threshold, String errorCode, Instant now);

    /**
     * 把一个仍在进行的任务改为失败
     *
     * @param id        任务 ID
     * @param errorCode 失败原因的 i18n 键
     * @param now       结束时刻
     * @return {@code boolean} 更新时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    boolean failActive(Long id, String errorCode, Instant now);

    /**
     * 读取一批已到期的任务，包含用户已清除的任务，不受租户限制
     *
     * @param now   当前时刻
     * @param limit 本批最多读取的行数
     * @return {@link List} 按到期时间升序的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    List<SysTask> findExpired(Instant now, int limit);

    /**
     * 到期处理完成：清空到期时间，有结果文件的成功任务改为已过期
     *
     * @param id  任务 ID
     * @param now 处理时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    void markExpired(Long id, Instant now);


    /**
     * 锁定一条未清除的任务，需在事务中调用
     *
     * @param id 任务 ID
     * @return {@link SysTask} 任务；不存在或已清除时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    SysTask findForUpdate(Long id);

    /**
     * 浏览器执行的任务记下后端接收的一项结果，追加到 result.files，成功数加一并刷新心跳
     *
     * @param id      任务 ID
     * @param ownerId 发起人 ID
     * @param index   处理对象的批内序号
     * @param file    单项结果（JSON 对象）
     * @param now     当前时间
     * @return {@link SysTask} 记下后的任务；任务不在进行中、不是本人发起或序号已记过时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    SysTask recordItem(Long id, Long ownerId, int index, String file, Instant now);

    /**
     * 锁定当前事务中的任务提交名额
     *
     * @param tenantId 工作区租户
     * @param userId   用户ID
     * @param type     任务类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    void lockSubmissions(Long tenantId, Long userId, String type);

    /**
     * 把重试任务与原任务关联
     *
     * @param id      记录 ID
     * @param retryId 重试任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    void recordRetry(Long id, Long retryId);

    /**
     * 文件读取完成后登记导入行数
     *
     * @param id    记录 ID
     * @param total 导入总行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    void recordTotal(Long id, int total);

    /**
     * 固定首次执行时的筛选结果与顺序
     *
     * @param id  记录 ID
     * @param ids 按生成顺序排列的业务记录 ID
     * @return {@code boolean} 首次保存筛选结果时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    boolean recordSelection(Long id, List<Long> ids);

    /**
     * 汇总全系统后台任务的排队中、运行中与指定时刻以来的失败数，供平台监控展示
     *
     * @param failedSince 统计失败数的起始时刻
     * @return {@link MonitorTaskQueueSummary} 后台任务队列汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    MonitorTaskQueueSummary countMonitorSummary(Instant failedSince);
}
