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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import org.apache.commons.lang3.StringUtils;

/**
 * 业务模块定义的任务类型，按“模块:编码”保存到 sys_task.type
 * 显示名称使用词条 {@code task.type.<module>.<code>}
 *
 * @param module 业务模块，例如 system
 * @param code   模块内的任务编码，例如 file-upload
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
public record TaskType(String module, String code) {

    /**
     * 类型键中模块与编码的分隔符
     */
    public static final String SEPARATOR = Chars.COLON;

    /**
     * 名称词条的前缀
     */
    private static final String NAME_KEY_PREFIX = "task.type.";

    /**
     * 模块和编码都必须填写，且不能包含分隔符，定义常量时即拒绝
     */
    public TaskType {
        if (StringUtils.isBlank(module) || StringUtils.isBlank(code)) {
            throw new IllegalArgumentException("任务类型必须指定模块和编码");
        }
        if (module.contains(SEPARATOR) || code.contains(SEPARATOR)) {
            throw new IllegalArgumentException("任务类型的模块和编码不能包含 %s".formatted(SEPARATOR));
        }
    }

    /**
     * 由任务类型来源创建，各模块的类型常量都这样写，模块和编码不必再写成字符串
     *
     * @param source 任务类型来源
     * @return {@link TaskType} 对应的任务类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public static TaskType of(TaskTypeSource source) {
        return new TaskType(source.getModule(), source.getCode());
    }

    /**
     * 解析保存的类型键，与 {@link #key()} 互逆
     *
     * @param key 类型键，例如 system:file-upload
     * @return {@link TaskType} 对应的任务类型
     * @throws IllegalArgumentException 格式不正确时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public static TaskType parse(String key) {
        int index = key == null ? -1 : key.indexOf(SEPARATOR);
        if (index < 0) {
            throw new IllegalArgumentException("任务类型格式不正确");
        }
        return new TaskType(key.substring(0, index), key.substring(index + 1));
    }

    /**
     * 保存到 sys_task.type 的类型键
     *
     * @return {@link String} 模块:编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public String key() {
        return module + SEPARATOR + code;
    }

    /**
     * 名称的 i18n 键
     *
     * @return {@link String} task.type.模块.编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public String nameKey() {
        return NAME_KEY_PREFIX + module + Chars.DOT + code;
    }
}
