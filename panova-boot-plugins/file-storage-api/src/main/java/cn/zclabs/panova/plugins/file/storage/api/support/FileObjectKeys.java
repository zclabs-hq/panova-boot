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

package cn.zclabs.panova.plugins.file.storage.api.support;

import cn.zclabs.panova.common.constants.Chars;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.Set;

/**
 * 校验文件在存储内的相对路径，禁止访问存储目录之外的位置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public final class FileObjectKeys {
    /**
     * 文件路径的长度上限，与数据库 object_key 列一致
     */
    private static final int MAX_KEY_LENGTH = 512;

    /**
     * 父目录跳转段不能出现在相对对象键中
     */
    private static final String PARENT_DIRECTORY = "..";

    /**
     * 空段与目录跳转段均不能作为对象路径
     */
    private static final Set<String> INVALID_SEGMENTS = Set.of(Chars.EMPTY, Chars.DOT, PARENT_DIRECTORY);

    private FileObjectKeys() {
    }

    /**
     * 校验文件相对路径，拒绝空路径、绝对路径、目录跳转和控制字符
     *
     * @param key 已登记的实际对象键
     * @return {@link String} 通过校验的原键，不修改已有对象位置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public static String check(String key) {
        if (StringUtils.isBlank(key)
            || key.length() > MAX_KEY_LENGTH
            || key.startsWith(Chars.SLASH)
            || key.contains(Chars.BACKSLASH)
            || key.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("对象键格式不正确");
        }
        if (Arrays.stream(key.split(Chars.SLASH, -1)).anyMatch(INVALID_SEGMENTS::contains)) {
            throw new IllegalArgumentException("对象键格式不正确");
        }
        return key;
    }

    /**
     * 仅在创建新文件时拼接配置前缀，读取已有文件时直接使用文件记录中的路径
     *
     * @param prefix 仅用于新对象的前缀
     * @param key    新文件尚未加前缀的相对路径
     * @return {@link String} 加入配置前缀后的完整相对路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public static String withPrefix(String prefix, String key) {
        check(key);
        if (StringUtils.isBlank(prefix)) {
            return key;
        }
        String objectKey = String.join(Chars.SLASH, check(prefix), key);
        return check(objectKey);
    }
}
