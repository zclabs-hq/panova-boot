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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.infrastructure.security.secret.SecretFormValues;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysFileStorageAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageTestDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageDriverVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileStorage;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysFileStorageRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageProbe;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageRegistry;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.FileStorageDriver;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageFieldDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 管理平台文件存储配置及连接测试，标识和驱动创建后不可修改
 * 密钥加密保存，留空保持原值；保存只校验配置格式，连通性由测试接口检查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysFileStorageService extends AbstractService<SysFileStorage, SysFileStorageVO, SysFileStorageQueryDTO,
    SysFileStorageCreateDTO, SysFileStorageUpdateDTO, SysFileStorageRepository> {

    /**
     * 新建配置连接测试时使用的临时标识
     */
    private static final String PROBE_CODE = "connection-test";

    private final SysFileRepository sysFileRepository;
    private final SysFileStorageRepository sysFileStorageRepository;
    private final SysTenantRepository sysTenantRepository;

    private final OperationLogRecorder operationLog;

    private final SysFileStorageAssembler sysFileStorageAssembler;

    private final FileStorageRegistry fileStorageRegistry;

    private final SecretCipher secretCipher;

    @Override
    protected SysFileStorageRepository repository() {
        return sysFileStorageRepository;
    }

    @Override
    protected SysFileStorageAssembler assembler() {
        return sysFileStorageAssembler;
    }

    /**
     * 已启用的驱动及配置项
     *
     * @return {@link List} 驱动列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    public List<SysFileStorageDriverVO> listDrivers() {
        WorkspaceContextGuard.assertPlatform();
        return fileStorageRegistry.drivers().stream()
            .map(driver -> sysFileStorageAssembler.toDriverVO(driver.provider(), driver.fields()))
            .toList();
    }

    /**
     * 分页查询存储配置
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 不含密钥值的存储配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public RPage<SysFileStorageVO> page(SysFileStorageQueryDTO queryDTO) {
        WorkspaceContextGuard.assertPlatform();
        return super.page(queryDTO).map(this::withProviderAvailability);
    }

    /**
     * 查询存储配置详情
     *
     * @param id 配置 ID
     * @return {@link SysFileStorageVO} 不含密钥值的存储配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    public SysFileStorageVO getById(Long id) {
        WorkspaceContextGuard.assertPlatform();
        SysFileStorageVO storage = Optional.ofNullable(super.getById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "file.storage.not-found"));
        return withProviderAvailability(storage);
    }

    /**
     * 新建存储配置，新配置为启用、非默认
     *
     * @param createDTO 存储标识、驱动和配置项
     * @return {@link Long} 配置 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    @BizTransactional
    public Long create(SysFileStorageCreateDTO createDTO) {
        WorkspaceContextGuard.assertPlatform();
        FileStorageDriver driver = fileStorageRegistry.requireDriver(createDTO.getProvider());
        if (sysFileStorageRepository.existsByCode(createDTO.getCode())) {
            throw BizException.i18n("file.storage.code.exists", createDTO.getCode());
        }
        SecretFormValues prepared = prepare(driver, createDTO.getConfig(), Map.of(), List.of(), true);
        validate(createDTO.getCode(), createDTO.getName(), driver.provider(), prepared.values());

        SysFileStorage storage = toCreateEntity(createDTO);
        storage.setConfig(JsonUtils.toJson(prepared.plain()));
        storage.setSecretConfig(JsonUtils.toJson(prepared.encrypted()));
        sysFileStorageRepository.save(storage);
        operationLog.create(storage.getId(), storage.getCode())
            .record("system.operation.storage.create");
        return storage.getId();
    }

    /**
     * 修改名称、配置项和备注；修改后的配置在事务提交后对新请求生效
     *
     * @param updateDTO 修改内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Override
    @BizTransactional
    public void update(SysFileStorageUpdateDTO updateDTO) {
        // 1. 校验平台身份和版本，合并保留的密钥后按驱动要求检查完整配置
        WorkspaceContextGuard.assertPlatform();
        SysFileStorage storage = requireStorage(updateDTO.getId());
        VersionChecks.assertMatches(storage.getVersion(), updateDTO.getVersion());
        FileStorageDriver driver = fileStorageRegistry.requireDriver(storage.getProvider());
        SecretFormValues prepared = prepare(driver, updateDTO.getConfig(),
            JsonUtils.toStringMap(storage.getSecretConfig()), updateDTO.getClearedSecrets(), true);
        validate(storage.getCode(), updateDTO.getName(), storage.getProvider(), prepared.values());

        // 2. 分别保存普通配置和密文，版本冲突时拒绝更新
        SysFileStorage changes = toUpdateEntity(updateDTO);
        changes.setConfig(JsonUtils.toJson(prepared.plain()));
        changes.setSecretConfig(JsonUtils.toJson(prepared.encrypted()));
        VersionChecks.assertUpdated(sysFileStorageRepository.update(changes));

        // 3. 登记提交后的实例缓存清理，并记录本次修改
        String code = storage.getCode();
        AfterCommitAction.run(() -> fileStorageRegistry.evict(code));
        operationLog.update(updateDTO.getId(), storage.getCode())
            .record("system.operation.storage.update");
    }

    /**
     * 启用或停用；停用后不再接收新上传，已有文件仍可读取，默认存储不能停用
     *
     * @param id     配置 ID
     * @param status 目标状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @BizTransactional
    public void updateStatus(Long id, Integer status) {
        // 1. 校验平台身份和目标状态，默认存储不能停用
        WorkspaceContextGuard.assertPlatform();
        if (!CommonStatus.isValid(status)) {
            throw BizException.i18n("common.status.invalid");
        }

        SysFileStorage storage = requireStorage(id);
        if (Objects.equals(storage.getStatus(), status)) {
            return;
        }
        if (storage.isDefaultStorage() && CommonStatus.DISABLED.matches(status)) {
            throw BizException.i18n("file.storage.default.disable");
        }

        // 2. 写入状态（停用时附加非默认保护，同态不递增），没有更新到记录时拒绝继续
        if (sysFileStorageRepository.updateStatus(id, status) == 0) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }

        // 3. 提交后清理存储实例缓存，回滚时仍使用原实例并记录操作日志
        String code = storage.getCode();
        AfterCommitAction.run(() -> fileStorageRegistry.evict(code));
        operationLog.update(id, storage.getCode())
            .record("system.operation.storage.status");
    }

    /**
     * 设为平台默认存储；只能选择已启用且驱动可用的存储
     *
     * @param id 配置 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void setDefault(Long id) {
        WorkspaceContextGuard.assertPlatform();
        SysFileStorage storage = requireStorage(id);
        if (storage.isDefaultStorage()) {
            return;
        }
        if (!storage.isEnabled() || !fileStorageRegistry.hasDriver(storage.getProvider())) {
            throw BizException.i18n("file.storage.default.unavailable");
        }
        sysFileStorageRepository.clearDefault();
        if (sysFileStorageRepository.markDefault(id) == 0) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        operationLog.update(id, storage.getCode())
            .record("system.operation.storage.default");
    }

    /**
     * 删除存储配置；默认存储、仍被租户指定的存储和仍有文件记录（含未物理清理的已删除文件）的存储不能删除
     *
     * @param ids 配置 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    @BizTransactional
    @Override
    public void remove(Collection<Long> ids) {
        // 1. 仅平台可删除，先确认全部目标记录都存在
        WorkspaceContextGuard.assertPlatform();
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        List<SysFileStorage> storages = sysFileStorageRepository.findByIds(ids);
        if (storages.size() != ids.stream().distinct().count()) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "file.storage.not-found");
        }

        // 2. 整批检查默认项和引用关系，任一记录不可删除时整批拒绝
        for (SysFileStorage storage : storages) {
            if (storage.isDefaultStorage()) {
                throw BizException.i18n("file.storage.default.remove");
            }
            if (sysTenantRepository.existsByFileStorageCode(storage.getCode())) {
                throw BizException.i18n("file.storage.assigned", storage.getCode());
            }
            if (sysFileRepository.existsByStorageCode(storage.getCode())) {
                throw BizException.i18n("file.storage.referenced", storage.getCode());
            }
        }

        // 3. 批量删除记录，事务提交后再移除缓存实例
        sysFileStorageRepository.removeByIds(storages.stream().map(SysFileStorage::getId).toList());
        List<String> codes = storages.stream().map(SysFileStorage::getCode).toList();
        AfterCommitAction.run(() -> codes.forEach(fileStorageRegistry::evict));
        storages.forEach(storage -> operationLog.delete(storage.getId(), storage.getCode())
            .record("system.operation.storage.remove"));
    }

    /**
     * 测试连接时写入一个临时文件，查询其元数据后删除；不保存本次配置
     *
     * @param testDTO 表单中的配置；编辑已有配置时未填写的密钥沿用原值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    public void test(SysFileStorageTestDTO testDTO) {
        // 1. 检查平台身份，编辑已有存储配置时读取原驱动和密钥
        WorkspaceContextGuard.assertPlatform();
        String code = PROBE_CODE;
        String provider = testDTO.getProvider();
        Map<String, String> existingSecrets = Map.of();
        if (testDTO.getId() != null) {
            SysFileStorage storage = requireStorage(testDTO.getId());
            code = storage.getCode();
            provider = storage.getProvider();
            existingSecrets = JsonUtils.toStringMap(storage.getSecretConfig());
        }

        // 2. 合并本次配置与保留的密钥，并按驱动要求校验
        FileStorageDriver driver = fileStorageRegistry.requireDriver(provider);
        SecretFormValues prepared = prepare(driver, testDTO.getConfig(), existingSecrets,
            testDTO.getClearedSecrets(), false);

        // 3. 创建临时实例执行连接测试，结束后关闭，不保存本次配置
        try (FileStorage storage = fileStorageRegistry.open(code, code, provider, prepared.values())) {
            FileStorageProbe.check(storage);
        } catch (BizException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("文件存储连接测试失败, storageCode={}, provider={}", code, provider, ex);
            throw BizException.i18n("file.storage.test.failed");
        }
    }

    /**
     * 按驱动字段合并提交的配置与已保存的密文，规则见 {@link SecretCipher#merge}
     *
     * @param driver          驱动
     * @param submitted       提交的配置，可为空
     * @param existingSecrets 已保存的密钥密文
     * @param clearedSecrets  需要清除的密钥字段
     * @param encrypt         是否加密新填写的密钥；连接测试不加密
     * @return {@link SecretFormValues} 整理后的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private SecretFormValues prepare(FileStorageDriver driver, Map<String, String> submitted,
                                     Map<String, String> existingSecrets, List<String> clearedSecrets,
                                     boolean encrypt) {
        List<String> keys = driver.fields().stream().map(FileStorageFieldDTO::key).toList();
        Set<String> secretKeys = driver.fields().stream().filter(FileStorageFieldDTO::secret)
            .map(FileStorageFieldDTO::key).collect(Collectors.toSet());
        return secretCipher.merge(keys, secretKeys, submitted, existingSecrets, clearedSecrets, encrypt);
    }

    /**
     * 按完整配置创建一次实例以校验格式，随即关闭
     *
     * @param code     存储标识
     * @param name     显示名称
     * @param provider 驱动标识
     * @param values   已解密的完整配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private void validate(String code, String name, String provider, Map<String, String> values) {
        try (FileStorage _ = fileStorageRegistry.open(code, name, provider, values)) {
            log.debug("文件存储配置校验通过, storageCode={}", code);
        } catch (BizException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("文件存储配置校验失败, storageCode={}, provider={}", code, provider, ex);
            throw BizException.i18n("file.storage.config.invalid-settings");
        }
    }

    /**
     * 读取未删除的存储配置
     *
     * @param id 配置 ID
     * @return {@link SysFileStorage} 存储配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private SysFileStorage requireStorage(Long id) {
        return Optional.ofNullable(sysFileStorageRepository.findById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "file.storage.not-found"));
    }

    /**
     * 补充驱动是否已启用
     *
     * @param storage 存储配置
     * @return {@link SysFileStorageVO} 同一对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private SysFileStorageVO withProviderAvailability(SysFileStorageVO storage) {
        storage.setProviderAvailable(fileStorageRegistry.hasDriver(storage.getProvider()));
        return storage;
    }
}
