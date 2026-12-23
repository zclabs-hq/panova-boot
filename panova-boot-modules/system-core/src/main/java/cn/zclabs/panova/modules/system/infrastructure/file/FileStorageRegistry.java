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

package cn.zclabs.panova.modules.system.infrastructure.file;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.application.assembler.SysFileStorageAssembler;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageOptionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileStorage;
import cn.zclabs.panova.modules.system.domain.repository.SysFileStorageRepository;
import cn.zclabs.panova.modules.system.infrastructure.support.AbstractDriverRegistry;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.FileStorageDriver;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageConfigDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 按存储标识缓存实例，定期核对配置版本，修改节点提交后立即失效
 * 替换实例延迟后在下一次核对时关闭，避免中断下载
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Slf4j
@Component
public class FileStorageRegistry extends AbstractDriverRegistry<FileStorageDriver, FileStorage,
    SysFileStorage, FileStorageRegistry.CachedStorage> {

    /**
     * 驱动配置校验消息的前缀：公共的字段必填、无效提示，以及存储地址的格式提示；其唯一参数为配置键
     */
    private static final String[] CONFIG_MESSAGE_PREFIXES = {"common.field.", "file.storage.config."};

    /**
     * 存储配置仓储
     */
    private final SysFileStorageRepository sysFileStorageRepository;

    /**
     * 存储配置转换
     */
    private final SysFileStorageAssembler sysFileStorageAssembler;

    /**
     * 登记插件提供的驱动；驱动标识重复时启动失败
     *
     * @param drivers                  已启用插件的驱动
     * @param sysFileStorageRepository 存储配置仓储
     * @param secretCipher             密钥配置解密
     * @param sysFileStorageAssembler  存储配置转换
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public FileStorageRegistry(List<FileStorageDriver> drivers, SysFileStorageRepository sysFileStorageRepository,
                               SecretCipher secretCipher, SysFileStorageAssembler sysFileStorageAssembler) {
        super(drivers, FileStorageDriver::provider, "文件存储驱动标识重复: %s", secretCipher);
        this.sysFileStorageRepository = sysFileStorageRepository;
        this.sysFileStorageAssembler = sysFileStorageAssembler;
    }

    /**
     * 取得存储实例，用于读取、分享和删除已有文件；停用的存储仍可使用
     *
     * @param code 存储标识
     * @return {@link FileStorage} 存储实例
     * @throws BizException 配置不存在、驱动未启用或配置不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public FileStorage get(String code) {
        return current(code).instance();
    }

    /**
     * 取得可接收新上传的存储实例
     *
     * @param code 存储标识
     * @return {@link FileStorage} 已启用的存储实例
     * @throws BizException 存储已停用或不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    public FileStorage getUploadable(String code) {
        CachedStorage cached = current(code);
        if (!cached.enabled()) {
            throw BizException.i18n("file.storage.disabled");
        }
        return cached.instance();
    }

    /**
     * 取得平台默认存储
     *
     * @return {@link FileStorage} 默认存储实例
     * @throws BizException 未设置默认存储或默认存储不可用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public FileStorage getDefault() {
        SysFileStorage defaultStorage = sysFileStorageRepository.findDefault();
        if (defaultStorage == null) {
            throw BizException.i18n("file.storage.default.missing");
        }
        return getUploadable(defaultStorage.getCode());
    }

    /**
     * 按完整配置创建新实例，不进入缓存；用于保存前校验和连接测试，调用方负责关闭
     * 配置错误中的字段名按请求语言翻译，与表单名称保持一致
     *
     * @param code     存储标识
     * @param name     显示名称
     * @param provider 驱动标识
     * @param values   已解密的完整配置
     * @return {@link FileStorage} 新实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public FileStorage open(String code, String name, String provider, Map<String, String> values) {
        return openInstance(provider, CONFIG_MESSAGE_PREFIXES, "file.storage.field.%s.%s",
            driver -> driver.create(code, name, new FileStorageConfigDTO(values)));
    }

    /**
     * 文件管理筛选和分享使用的存储列表，不含地址或凭据；不可用的存储标记为不支持分享
     *
     * @param policyLimit 当前工作区上传规则允许的分享秒数上限
     * @return {@link List} 未删除的存储配置，包含已停用的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public List<SysFileStorageOptionVO> listOptions(long policyLimit) {
        return sysFileStorageRepository.findAll().stream()
            .map(row -> {
                long maxShareSeconds = shareSeconds(row.getCode());
                return sysFileStorageAssembler.toOptionVO(row, maxShareSeconds > 0, Math.min(maxShareSeconds, policyLimit));
            })
            .toList();
    }

    @Override
    protected BizException providerRequiredException() {
        return BizException.i18n("file.storage.provider.required");
    }

    @Override
    protected BizException providerUnavailableException(String provider) {
        var providerName = new DefaultMessageSourceResolvable(
            new String[]{"file.storage.provider.%s".formatted(provider)}, provider);
        return BizException.i18n("file.storage.provider.unavailable", providerName);
    }

    @Override
    protected BizException entryUnavailableException(String code) {
        return BizException.i18n("file.storage.unavailable");
    }

    @Override
    protected SysFileStorage loadRow(String code) {
        return sysFileStorageRepository.findByCode(code);
    }

    @Override
    protected Integer rowVersion(SysFileStorage row) {
        return row.getVersion();
    }

    @Override
    protected CachedStorage refreshEntry(CachedStorage existing, SysFileStorage row, long now) {
        return new CachedStorage(existing.instance(), row.getVersion(), row.isEnabled(), now);
    }

    @Override
    protected CachedStorage createEntry(SysFileStorage row, long now) {
        return new CachedStorage(build(row), row.getVersion(), row.isEnabled(), now);
    }

    @Override
    protected void logCloseFailure(FileStorage instance, Exception ex) {
        log.warn("文件存储实例关闭失败, storageCode={}", instance.code(), ex);
    }

    /**
     * 按配置创建实例；驱动缺失或配置不可用时记录原因并返回统一提示
     *
     * @param row 存储配置
     * @return {@link FileStorage} 新实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private FileStorage build(SysFileStorage row) {
        try {
            Map<String, String> values = decryptConfig(row.getConfig(), row.getSecretConfig());
            return open(row.getCode(), row.getName(), row.getProvider(), values);
        } catch (RuntimeException ex) {
            log.warn("文件存储不可用, storageCode={}, provider={}, reason={}", row.getCode(), row.getProvider(),
                ex.getMessage());
            throw BizException.i18n("file.storage.unavailable");
        }
    }

    /**
     * 读取实例允许的分享秒数，实例不可用时视为不支持分享
     *
     * @param code 存储标识
     * @return {@code long} 分享秒数上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private long shareSeconds(String code) {
        try {
            return get(code).maxShareSeconds();
        } catch (BizException ex) {
            return 0;
        }
    }

    /**
     * 缓存的实例及其配置版本
     *
     * @param instance  存储实例
     * @param version   创建时的配置版本
     * @param enabled   是否可接收新上传
     * @param checkedAt 最近一次核对版本的时间，{@link System#nanoTime()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    protected record CachedStorage(FileStorage instance, Integer version, boolean enabled,
                                   long checkedAt) implements CachedEntry<FileStorage> {
    }
}
