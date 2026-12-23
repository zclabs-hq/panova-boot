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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskErrorDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSourceFileDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.controller.vo.task.SysTaskVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysTask;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTaskDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.Map;

/**
 * 后台任务的对象转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysTaskAssembler {

    /**
     * 领域状态转换为持久化数据
     *
     * @param entity 任务领域状态
     * @return {@link SysTaskDO} 待写入的持久化状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    SysTaskDO toDO(SysTask entity);

    /**
     * 持久化数据转换为领域实体
     *
     * @param data 任务持久化状态
     * @return {@link SysTask} 任务领域状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    SysTask toEntity(SysTaskDO data);

    /**
     * 生成交给处理器的快照
     *
     * @param task 任务领域状态
     * @return {@link TaskExecutionDTO} 任务快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Mapping(target = "type", source = "type", qualifiedByName = "taskType")
    @Mapping(target = "ownerId", source = "createdBy")
    @Mapping(target = "total", source = "total", defaultValue = "0")
    TaskExecutionDTO toExecution(SysTask task);

    /**
     * 读取任务的基础信息，解析结果并按当前语言翻译任务类型
     *
     * @param task     任务
     * @param category 任务分类
     * @return {@link SysTaskVO} 任务信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Mapping(target = "typeName", source = "task.type", qualifiedByName = "typeName")
    @Mapping(target = "title", ignore = true)
    @Mapping(target = "templateName", ignore = true)
    @Mapping(target = "purposeName", ignore = true)
    @Mapping(target = "remark", ignore = true)
    @Mapping(target = "locale", ignore = true)
    @Mapping(target = "formats", ignore = true)
    @Mapping(target = "total", source = "task.total", defaultValue = "0")
    @Mapping(target = "succeeded", source = "task.succeeded", defaultValue = "0")
    @Mapping(target = "failed", source = "task.failed", defaultValue = "0")
    @Mapping(target = "result", source = "task.result", qualifiedByName = "resultMap")
    @Mapping(target = "sourceFiles", ignore = true)
    @Mapping(target = "resultFiles", ignore = true)
    @Mapping(target = "errors", ignore = true)
    @Mapping(target = "hasResultFile", ignore = true)
    @Mapping(target = "hasSourceFile", ignore = true)
    @Mapping(target = "canDownloadResult", ignore = true)
    @Mapping(target = "canDownloadSource", ignore = true)
    @Mapping(target = "errorMessage", ignore = true)
    SysTaskVO toVO(SysTask task, String category);

    /**
     * 将导入错误转为任务错误，保留文件名或单据号、行号和页码
     *
     * @param error 导入错误
     * @return {@link TaskErrorDTO} 任务错误
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    TaskErrorDTO toTaskError(ImportErrorDTO error);

    /**
     * 将已核对归属的源文件转为任务摘要，缺少文件大小时按 0 字节显示
     *
     * @param file 任务源文件
     * @return {@link TaskSourceFileDTO} 用于展示的文件信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Mapping(target = "fileId", source = "id")
    @Mapping(target = "name", source = "originalName")
    @Mapping(target = "size", source = "sizeBytes", defaultValue = "0L")
    TaskSourceFileDTO toSourceFile(SysFile file);

    /**
     * 任务类型编码转枚举
     *
     * @param type 类型编码
     * @return {@link TaskType} 任务类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Named("taskType")
    default TaskType taskType(String type) {
        return TaskType.parse(type);
    }

    /**
     * 任务类型的显示名称，没有配置时显示类型编码
     *
     * @param type 类型编码
     * @return {@link String} 名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Named("typeName")
    default String typeName(String type) {
        return I18nUtils.getMessageOrDefault(TaskType.parse(type).nameKey(), type);
    }

    /**
     * 读取任务结果
     * <p>
     * 读成 Map 而不是 JsonNode，其中的 Long 才会按全局规则输出为字符串，前端读到的 ID 不丢精度
     *
     * @param json 结果 JSON
     * @return {@link Map} 结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Named("resultMap")
    @SuppressWarnings("unchecked")
    default Map<String, Object> resultMap(String json) {
        return JsonUtils.fromJson(json, Map.class);
    }
}
