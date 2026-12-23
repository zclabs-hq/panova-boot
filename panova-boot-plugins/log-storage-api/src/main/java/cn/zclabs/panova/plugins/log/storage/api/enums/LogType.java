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

package cn.zclabs.panova.plugins.log.storage.api.enums;

/**
 * 日志类型，作存储登记的键，不绑定物理表名；OPERATION 同步写；API / EXCEPTION / LOGIN 可缓冲；DATA_CHANGE 只经触发器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public enum LogType {

    /**
     * 操作日志，应用同步单条写入
     */
    OPERATION,

    /**
     * 数据变更日志，只经库内触发器落库，应用侧 INSERT 拒绝
     */
    DATA_CHANGE,

    /**
     * 接口日志，可投递缓冲后批量写
     */
    API,

    /**
     * 异常日志，可投递缓冲后批量写
     */
    EXCEPTION,

    /**
     * 登录日志，可投递缓冲后批量写
     */
    LOGIN
}
