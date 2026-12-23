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

package cn.zclabs.panova.common.enums;

/**
 * 业务操作类型，供单据操作记录筛选和图标展示，对应 log_operation.operation_type
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@ContractEnum(dict = true)
public enum OperationType {

    /**
     * 新建
     */
    CREATE,

    /**
     * 修改，包括启停用、调整授权、改密码、绑定账号、保存设置、设为默认
     */
    UPDATE,

    /**
     * 删除，包括清理记录
     */
    DELETE,

    /**
     * 执行业务动作，如发布、撤回、发送、重试、手动触发、终止
     */
    EXECUTE,

    /**
     * 读取或输出数据，如下载、分享、导出、查看完整接收地址
     */
    EXPORT,

    /**
     * 上传附件
     */
    FILE_UPLOAD,

    /**
     * 删除附件
     */
    FILE_REMOVE
}
