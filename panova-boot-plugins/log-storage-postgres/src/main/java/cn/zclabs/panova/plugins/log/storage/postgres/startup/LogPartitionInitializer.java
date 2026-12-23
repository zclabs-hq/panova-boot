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

package cn.zclabs.panova.plugins.log.storage.postgres.startup;

import cn.zclabs.panova.plugins.log.storage.postgres.schedule.LogPartitionCreationJob;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.InitializingBean;

/**
 * 启动时预建日志分区，并补偿默认分区中实际有数据的周期
 * <p>
 * 补建失败只记录错误、不中止启动：日志表都有 DEFAULT 分区，缺少日期分区时日志仍可写入，
 * 之后由定时补建任务继续补齐
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@RequiredArgsConstructor
public class LogPartitionInitializer implements InitializingBean {

    /**
     * 启动时调用分区创建任务，创建缺少的日志分区
     */
    private final LogPartitionCreationJob logPartitionCreationJob;

    /**
     * 补建缺少的日志分区，单表失败由补建任务记录错误后继续处理其他表
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Override
    public void afterPropertiesSet() {
        logPartitionCreationJob.createMissingPartitions();
    }
}
