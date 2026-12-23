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

package cn.zclabs.panova.plugins.job.scheduler.bridge.vo;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 执行器分组与注册地址
 *
 * @param id              执行器分组 ID
 * @param appName         执行器标识
 * @param name            执行器名称
 * @param addressType     地址类型，0 为自动注册、1 为手动录入
 * @param addressList     执行器地址列表
 * @param accessTokenFlag 是否已设置通信令牌；令牌原文不对浏览器返回，编辑时留空表示保留原令牌
 * @param updateTime      更新时间
 * @param registryList    在线注册地址
 * @param version         配置版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
public record JobExecutorVO(Integer id, @JsonProperty("appname") String appName, String name, Integer addressType,
                            String addressList, boolean accessTokenFlag, String updateTime, List<String> registryList,
                            Integer version) {
}
