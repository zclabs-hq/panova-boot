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

package cn.zclabs.panova.modules.system.api.task.spi;

import cn.zclabs.panova.modules.system.api.task.TaskCancelledException;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskPreparationDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;

import java.io.InputStream;

/**
 * 后台任务类型的处理器，按 {@link #type()} 唯一登记
 * 后台任务由 {@link #prepare} 和 {@link #handle} 处理，浏览器任务由 {@link #prepareBrowser}、{@link #receive} 和 {@link #complete} 处理
 * 后台任务恢复原工作区，按类型选择系统身份或复核后的发起人身份
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
public interface TaskHandler {

    /**
     * 是否按发起人当前角色和行级数据权限执行
     *
     * @return {@code boolean} 需要发起人身份时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default boolean runAsInitiator() {
        return false;
    }

    /**
     * 按任务提交时的业务场景确定所需权限
     *
     * @param task 已登记的任务及其输入
     * @return {@link String} 执行该任务需要的权限码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default String requiredPermission(TaskExecutionDTO task) {
        throw new IllegalStateException("任务未声明执行权限");
    }

    /**
     * 下载结果前按当前工作区复核业务记录
     *
     * @param task 已结束的任务及其业务范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default void checkResultAccess(TaskExecutionDTO task) {
    }

    /**
     * 本处理器负责的任务类型
     *
     * @return {@link TaskType} 任务类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    TaskType type();

    /**
     * 登记后台任务前校验权限和上限，并补齐单号、总数和输入
     * 默认原样返回，由调用方负责校验
     *
     * @param request 任务类型、关联单据和请求内容
     * @return {@link TaskSubmitCommandDTO} 要登记的任务
     * @throws cn.zclabs.panova.common.exception.BizException 检查不通过时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default TaskSubmitCommandDTO prepare(TaskSubmitCommandDTO request) {
        return request;
    }

    /**
     * 浏览器执行的任务在登记前的准备：检查发起人权限和每个处理对象，返回要登记的任务和交给浏览器的内容
     *
     * @param request 任务类型、关联单据和请求内容
     * @return {@link TaskPreparationDTO} 要登记的任务、到期时间和给浏览器的响应
     * @throws cn.zclabs.panova.common.exception.BizException 检查不通过时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default TaskPreparationDTO prepareBrowser(TaskSubmitCommandDTO request) {
        throw new UnsupportedOperationException("任务类型 %s 不由浏览器执行".formatted(type().key()));
    }

    /**
     * 浏览器把一个处理对象的原件交给后端，处理器登记后返回要记入任务结果的单项结果
     * <p>
     * 在任务服务的事务中调用，任务已由服务核对属于当前用户、仍在进行；单项结果无法写入任务时整体回滚
     *
     * @param task  进行中的任务快照
     * @param index 处理对象的批内序号
     * @param name  原始文件名
     * @param input 原件流，由调用方关闭
     * @return {@link Object} 记入任务结果的单项结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default Object receive(TaskExecutionDTO task, int index, String name, InputStream input) {
        throw new UnsupportedOperationException("任务类型 %s 不接收原件".formatted(type().key()));
    }

    /**
     * 锁定任务行后核对剩余对象、更新计数并返回整批结果
     * 在任务服务事务内执行，进度提交后可见，返回后按计数结束任务
     *
     * @param task     进行中的任务快照
     * @param progress 进度入口
     * @return {@link Object} 结构化结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default Object complete(TaskExecutionDTO task, TaskProgress progress) {
        throw new UnsupportedOperationException("任务类型 %s 不由浏览器执行".formatted(type().key()));
    }

    /**
     * 执行任务；正常返回时按计数结束为成功或失败，非取消异常按失败处理
     * <p>
     * 由浏览器执行的类型（如附件上传）不在后端执行，保留默认实现
     *
     * @param task     任务快照
     * @param progress 进度与心跳入口
     * @return {@link TaskOutcomeDTO} 结果数据与结果文件
     * @throws TaskCancelledException 任务已被取消时由 {@code progress} 抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default TaskOutcomeDTO handle(TaskExecutionDTO task, TaskProgress progress) {
        throw new UnsupportedOperationException("任务类型 %s 不在后端执行".formatted(type().key()));
    }

    /**
     * 任务结束时写入操作日志的内容 i18n 键，日志关联任务的单据并附带任务 ID
     * <p>
     * 取消的任务不写；返回空时不写，附件上传这类由业务入口自行记录日志的类型保持为空
     *
     * @return {@link String} 操作内容的 i18n 键，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default String finishLogKey() {
        return null;
    }

    /**
     * 后台执行的任务登记后写入操作日志的内容 i18n 键，日志关联任务的单据并附带任务 ID
     *
     * @return {@link String} 操作内容的 i18n 键，可为空；为空时不写
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default String submitLogKey() {
        return null;
    }

    /**
     * 随任务保存的原件，例如导入时上传的工作簿，发起人可以从任务再次下载
     *
     * @param task 任务
     * @return {@link Long} 原件的文件 ID，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    default Long sourceFileId(TaskExecutionDTO task) {
        return null;
    }

    /**
     * 任务到期时的额外清理，由清理任务在任务所属工作区调用；结果文件由任务服务统一删除，这里不必处理
     *
     * @param task 到期的任务快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    default void expire(TaskExecutionDTO task) {
    }
}
