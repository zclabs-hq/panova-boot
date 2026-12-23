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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.contract.ContractEnumRegistry;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysDictAssembler;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.SysDictUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.SysDictGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.dict.SysDictVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.domain.repository.SysDictRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DictCache;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 字典应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Service
@RequiredArgsConstructor
public class SysDictService
    extends AbstractService<SysDict, SysDictVO, SysDictQueryDTO, SysDictCreateDTO, SysDictUpdateDTO, SysDictRepository> {

    private final SysDictAssembler sysDictAssembler;

    private final OperationLogRecorder operationLog;

    private final SysDictRepository sysDictRepository;

    private final SysDictItemService sysDictItemService;

    private final DictCache dictCache;

    private final SysDictGuard sysDictGuard;
    private final UserGuard userGuard;

    @Override
    protected SysDictRepository repository() {
        return sysDictRepository;
    }

    @Override
    protected SysDictAssembler assembler() {
        return sysDictAssembler;
    }

    /**
     * 创建字典（系统内置字典仅平台管理员可创建）
     *
     * @param createDTO 创建请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @BizTransactional
    public Long create(SysDictCreateDTO createDTO) {
        if (sysDictRepository.findByCode(createDTO.getCode()) != null) {
            throw BizException.i18n("system.dict.code.already-exists", createDTO.getCode());
        }
        SysDict dictType = toCreateEntity(createDTO);
        if (!dictType.isBuiltin() || userGuard.isCurrentPlatformAdmin()) {
            if (dictType.getSort() == null) {
                dictType.setSort(SysDict.nextSort(dictType.isBuiltin(), sysDictRepository.findMaxSort(dictType.isBuiltin())));
            }

            sysDictRepository.save(dictType);
            operationLog.create(dictType.getId(), dictType.getCode())
                .record("system.operation.dict.create");
            return dictType.getId();
        }
        throw BizException.i18n("system.dict.builtin.create-forbidden");
    }

    /**
     * 更新当前工作区可写的字典，保留编码和内置标记；内置字典仅平台管理员可修改
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @BizTransactional
    public void update(SysDictUpdateDTO updateDTO) {
        SysDict existing = Optional.ofNullable(sysDictRepository.findById(updateDTO.getId()))
            .orElseThrow(() -> BizException.i18n("system.dict.not-found"));
        sysDictGuard.assertWritable(existing);
        if (!existing.isBuiltin() || userGuard.isCurrentPlatformAdmin()) {
            SysDict patch = toUpdateEntity(updateDTO);
            patch.setCode(existing.getCode());
            patch.setBuiltin(existing.getBuiltin());
            VersionChecks.assertUpdated(sysDictRepository.update(patch));
            dictCache.evictAllForDictChange(existing.getCode());
            operationLog.update(updateDTO.getId(), existing.getCode())
                .record("system.operation.dict.update");
            return;
        }
        throw BizException.i18n("system.dict.builtin.update-forbidden");
    }

    /**
     * 批量删除字典（内置字典和绑定枚举的字典不能删除，级联删除字典项）
     *
     * @param ids 字典 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @BizTransactional
    public void remove(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }

        // 1. 查询当前工作区可见的字典，并校验每个查到的字典是否可写
        List<SysDict> dictList = sysDictRepository.findByIds(ids);
        dictList.forEach(sysDictGuard::assertWritable);

        // 2. 内置字典和绑定枚举的字典须保留，避免连带删除枚举值对应的字典项
        dictList.stream().filter(SysDict::isBuiltin).findFirst().ifPresent(_ -> {
            throw BizException.i18n("system.dict.builtin.delete-forbidden");
        });

        dictList.stream().filter(dict -> ContractEnumRegistry.isBound(dict.getCode())).findFirst().ifPresent(dict -> {
            throw BizException.i18n("system.dict.enum-bound.delete-forbidden", dict.getName());
        });

        // 3. 先删字典项，再删本次查到且通过校验的字典
        List<Long> existingIds = dictList.stream().map(SysDict::getId).toList();
        if (existingIds.isEmpty()) {
            return;
        }
        sysDictItemService.removeByDictIds(existingIds);
        sysDictRepository.removeByIds(existingIds);

        // 4. 使字典项缓存失效，让后续读取重新加载
        dictCache.evictChanged(dictList.stream().map(SysDict::getCode).toList());
        dictList.forEach(item -> operationLog.delete(item.getId(), item.getCode())
            .record("system.operation.dict.remove"));
    }
}
