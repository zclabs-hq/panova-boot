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

package cn.zclabs.panova.plugins.job.scheduler.bridge.spi;

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceFilterField;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceProvider;
import cn.zclabs.panova.plugins.job.scheduler.bridge.constants.JobDataResources;

import java.util.List;

/**
 * 任务调度数据资源提供方，向统一目录登记无本地实体的平台调度资源及白名单筛选字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public class JobDataResourceProvider implements DataResourceProvider {

    /**
     * 登记执行器、调度任务和执行记录三项平台资源及对应白名单筛选字段
     *
     * @return {@link List} 任务调度数据资源元数据列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Override
    public List<DataResourceMetadata> provide() {
        DataResourceFilterField idField = new DataResourceFilterField("id", "id", Integer.class);
        DataResourceFilterField appNameField = new DataResourceFilterField("appName", "app_name", String.class);
        DataResourceFilterField jobGroupField = new DataResourceFilterField("jobGroup", "job_group", Integer.class);

        return List.of(
            DataResourceMetadata.builder()
                .code(JobDataResources.EXECUTOR)
                .labelKey("data-resource.job.executor")
                .tableName("xxl_job_group")
                .filterFields(List.of("id", "appName"))
                .explicitFilterFields(List.of(idField, appNameField))
                .workspace(WorkspaceType.PLATFORM)
                .build(),
            DataResourceMetadata.builder()
                .code(JobDataResources.TASK)
                .labelKey("data-resource.job.task")
                .tableName("xxl_job_info")
                .filterFields(List.of("jobGroup"))
                .explicitFilterFields(List.of(jobGroupField))
                .workspace(WorkspaceType.PLATFORM)
                .build(),
            DataResourceMetadata.builder()
                .code(JobDataResources.EXECUTION)
                .labelKey("data-resource.job.execution")
                .tableName("xxl_job_log")
                .filterFields(List.of("jobGroup"))
                .explicitFilterFields(List.of(jobGroupField))
                .workspace(WorkspaceType.PLATFORM)
                .build()
        );
    }
}
