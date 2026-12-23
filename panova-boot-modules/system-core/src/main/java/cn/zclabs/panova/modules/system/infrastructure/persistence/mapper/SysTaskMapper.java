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

import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.dto.task.SysTaskMineQueryDTO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTaskDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 后台任务 Mapper
 * <p>
 * 用户从任务面板清除记录后，清理流程仍需读取这些任务并回收结果文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Mapper
public interface SysTaskMapper extends BaseMapper<SysTaskDO> {

    /**
     * 分页读取用户在指定工作区内未清除的任务，等待中和运行中的任务优先，同组内按创建时间和 ID 倒序；已结束的只列起始时间之后创建的
     *
     * @param page   分页参数
     * @param tenant 工作区租户，平台为 null
     * @param owner  发起人 ID
     * @param since  已结束任务的起始创建时间
     * @return {@link IPage} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    IPage<SysTaskDO> selectOwnerPage(IPage<SysTaskDO> page, @Param("tenant") Long tenant, @Param("owner") Long owner,
                                     @Param("since") Instant since);

    /**
     * 按筛选条件分页读取用户在指定工作区内未清除的任务
     *
     * @param page         分页参数
     * @param tenant       工作区租户，平台为 null
     * @param owner        发起人 ID
     * @param since        已结束任务的起始创建时间，包含全部历史时为 null
     * @param query        筛选条件，含状态、时间范围和关键词
     * @param types        过滤的任务类型键清单，为空时不按类型过滤
     * @param taskFileType 任务文件业务类型，用于按关联文件名匹配关键词
     * @return {@link IPage} 任务分页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    IPage<SysTaskDO> selectOwnerFilteredPage(IPage<SysTaskDO> page, @Param("tenant") Long tenant,
                                             @Param("owner") Long owner, @Param("since") Instant since,
                                             @Param("query") SysTaskMineQueryDTO query,
                                             @Param("types") List<String> types,
                                             @Param("taskFileType") FileBusinessType taskFileType);

    /**
     * 将中断的运行任务和超时的等待任务标为失败，返回发生变更的任务供调用方通知发起人
     *
     * @param threshold 早于此时刻视为中断
     * @param errorCode 中断原因的 i18n 键
     * @param now       结束时刻
     * @return {@link List} 改为失败的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    List<SysTaskDO> updateInterrupted(@Param("threshold") Instant threshold,
                                      @Param("errorCode") String errorCode, @Param("now") Instant now);

    /**
     * 把一个仍在进行的任务改为失败，用于到期处理前收尾
     *
     * @param id        任务 ID
     * @param errorCode 失败原因的 i18n 键
     * @param now       结束时刻
     * @return {@code int} 更新的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    int updateActiveToFailed(@Param("id") Long id, @Param("errorCode") String errorCode, @Param("now") Instant now);

    /**
     * 按到期时间读取一批已到期的任务，包含用户已清除的任务
     *
     * @param now   当前时刻
     * @param limit 本批最多读取的行数
     * @return {@link List} 按到期时间升序的任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    List<SysTaskDO> selectExpired(@Param("now") Instant now, @Param("limit") int limit);

    /**
     * 到期处理完成：清空到期时间，成功的任务改为已过期
     *
     * @param id  任务 ID
     * @param now 处理时刻
     * @return {@code int} 更新的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    int updateExpired(@Param("id") Long id, @Param("now") Instant now);


    /**
     * 锁定一条未清除的任务，用于确认上传等需要串行处理的操作
     *
     * @param id 任务 ID
     * @return {@link SysTaskDO} 任务；不存在或已清除时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    SysTaskDO selectForUpdate(@Param("id") Long id);

    /**
     * 浏览器执行的任务记下后端接收的一项结果：成功数加一并追加到 result.files，同一序号只记一次
     *
     * @param id    任务 ID
     * @param owner 发起人 ID
     * @param index 处理对象的批内序号
     * @param file  单项结果（JSON 对象）
     * @param now   当前时间，同时刷新心跳
     * @return {@link SysTaskDO} 更新后的任务；任务不在进行中、不是本人发起或序号已记过时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    SysTaskDO updateItemRecorded(@Param("id") Long id, @Param("owner") Long owner,
                                 @Param("index") int index, @Param("file") String file, @Param("now") Instant now);

    /**
     * 锁定同一工作区、发起人和任务类型的提交操作
     *
     * @param key 由工作区、发起人及任务类型组成的锁键
     * @return {@code int} 取得事务锁后返回 1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    int selectSubmissionLock(@Param("key") String key);

    /**
     * 在已锁定的原任务上记下重试任务 ID
     *
     * @param id      原任务 ID
     * @param retryId 重试任务 ID
     * @return {@code int} 更新的任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    int updateRetryId(@Param("id") Long id, @Param("retryId") Long retryId);

    /**
     * 只在第一次取数成功后固定清单，取消后的任务不再写入
     *
     * @param id    任务 ID
     * @param ids   有序记录 ID 的 JSON 数组
     * @param total 实际要处理的记录数
     * @return {@code int} 成功登记清单时返回 1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    int updateRecordIds(@Param("id") Long id, @Param("ids") String ids, @Param("total") int total);
}
