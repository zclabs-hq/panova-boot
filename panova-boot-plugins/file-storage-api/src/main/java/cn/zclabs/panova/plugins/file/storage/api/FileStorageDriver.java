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

package cn.zclabs.panova.plugins.file.storage.api;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.core.PluginDriver;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageConfigDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageFieldDTO;
import org.apache.commons.lang3.StringUtils;

import java.util.List;

/**
 * 文件存储驱动，声明配置项并据此创建 {@link FileStorage} 实例
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public interface FileStorageDriver extends PluginDriver {

    /**
     * 驱动标识，保存在存储配置中，创建后不可修改
     *
     * @return {@link String} 例如 local、s3
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    String provider();

    /**
     * 完整插件标识，提供方标识为空白时返回空串
     *
     * @return {@link String} 如 file-storage-local、file-storage-s3
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    default String pluginId() {
        String provider = provider();
        return StringUtils.isBlank(provider) ? Chars.EMPTY : "file-storage-" + provider;
    }

    /**
     * 配置项描述，前端据此渲染表单，文件模块据此区分密钥字段
     *
     * @return {@link List} 按展示顺序排列的配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    List<FileStorageFieldDTO> fields();

    /**
     * 按配置创建实例；只校验配置格式并初始化客户端，不访问远端服务
     *
     * @param code   存储配置标识
     * @param name   显示名称
     * @param config 已解密的完整配置
     * @return {@link FileStorage} 新实例，由调用方负责关闭
     * @throws cn.zclabs.panova.common.exception.BizException 配置缺少必填项或格式不正确
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    FileStorage create(String code, String name, FileStorageConfigDTO config);
}
