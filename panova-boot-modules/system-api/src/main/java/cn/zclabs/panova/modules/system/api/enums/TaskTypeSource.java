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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import lombok.Getter;

/**
 * 后台任务类型的来源，即各模块登记的任务类型
 * <p>
 * 模块的 {@link TaskType} 常量由这里构造，类型键只在这里写一次；名称词条仍按 {@link TaskType#nameKey()} 拼出
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Getter
@ContractEnum(code = "key")
public enum TaskTypeSource {

    /**
     * 单据文件上传，由浏览器执行
     */
    SYSTEM_FILE_UPLOAD("system", "file-upload"),

    /**
     * 单据文件打包下载，由后端生成 zip
     */
    SYSTEM_FILE_ZIP("system", "file-zip"),

    /**
     * 按导出模板批量生成文件
     */
    SYSTEM_EXPORT("system", "export"),

    /**
     * 按数据模板导出业务明细
     */
    SYSTEM_EXPORT_DATA("system", "export-data"),

    /**
     * 按导入模板读取工作簿并写入业务数据
     */
    SYSTEM_IMPORT("system", "import");

    /**
     * 所属模块
     */
    private final String module;

    /**
     * 模块内的类型编码
     */
    private final String code;

    /**
     * 保存到 sys_task.type 的类型键，模块:编码
     */
    private final String key;

    /**
     * 登记任务类型
     *
     * @param module 所属模块
     * @param code   模块内的类型编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    TaskTypeSource(String module, String code) {
        this.module = module;
        this.code = code;
        this.key = module + TaskType.SEPARATOR + code;
    }
}
