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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.contract.ContractEnumRegistry;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysDictItemAssembler;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.dict.item.SysDictItemUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.SysDictGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.dict.item.SysDictItemVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.domain.entity.SysDictItem;
import cn.zclabs.panova.modules.system.domain.repository.SysDictItemRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysDictRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DictCache;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 字典项应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Service
@RequiredArgsConstructor
public class SysDictItemService
    extends AbstractService<SysDictItem, SysDictItemVO, SysDictItemQueryDTO, SysDictItemCreateDTO, SysDictItemUpdateDTO, SysDictItemRepository> {

    private final SysDictItemAssembler sysDictItemAssembler;

    private final OperationLogRecorder operationLog;

    private final SysDictItemRepository sysDictItemRepository;
    private final SysDictRepository sysDictRepository;

    private final DictCache dictCache;

    private final SysDictGuard sysDictGuard;
    private final UserGuard userGuard;

    @Override
    protected SysDictItemRepository repository() {
        return sysDictItemRepository;
    }

    @Override
    protected SysDictItemAssembler assembler() {
        return sysDictItemAssembler;
    }

    /**
     * 在当前工作区可写的字典中新增字典项，内置项仅限平台管理员创建
     * 字典绑定枚举时，新增值必须来自该枚举
     *
     * @param createDTO 创建请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @BizTransactional
    public Long create(SysDictItemCreateDTO createDTO) {
        SysDict dictType = Optional.ofNullable(sysDictRepository.findById(createDTO.getDictId()))
            .orElseThrow(() -> BizException.i18n("system.dict-item.dict.invalid"));
        // 追加字典项受所属字典的写入范围限制
        sysDictGuard.assertWritable(dictType);

        if (ContractEnumRegistry.isBound(dictType.getCode())
            && !ContractEnumRegistry.contains(dictType.getCode(), createDTO.getValue())) {
            throw BizException.i18n("system.dict-item.enum-bound.value-not-allowed", dictType.getName());
        }

        SysDictItem item = toCreateEntity(createDTO);
        item.setDictCode(dictType.getCode());
        if (!item.isBuiltin() || userGuard.isCurrentPlatformAdmin()) {
            sysDictItemRepository.save(item);
            dictCache.evictAllForDictChange(dictType.getCode());
            operationLog.create(item.getId(), item.getDictCode())
                .record("system.operation.dict-item.create");
            return item.getId();
        }
        throw BizException.i18n("system.dict-item.builtin.create-forbidden");
    }

    /**
     * 更新字典项（内置字典项仅平台管理员可修改，绑定枚举的字典项不能改值，枚举中的值不能停用）
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @BizTransactional
    public void update(SysDictItemUpdateDTO updateDTO) {
        SysDictItem existing = Optional.ofNullable(sysDictItemRepository.findById(updateDTO.getId()))
            .orElseThrow(() -> BizException.i18n("system.dict-item.not-found"));

        // 字典项的写入范围由所属字典决定，租户工作区只能修改本租户字典的字典项
        SysDict parent = Optional.ofNullable(sysDictRepository.findById(existing.getDictId()))
            .orElseThrow(() -> BizException.i18n("system.dict-item.dict.invalid"));
        sysDictGuard.assertWritable(parent);

        if (!existing.isBuiltin() || userGuard.isCurrentPlatformAdmin()) {
            requireEnumValueKept(existing, updateDTO);

            SysDictItem patch = toUpdateEntity(updateDTO);
            patch.setDictId(existing.getDictId());
            patch.setDictCode(existing.getDictCode());
            patch.setBuiltin(existing.getBuiltin());
            VersionChecks.assertUpdated(sysDictItemRepository.update(patch));
            dictCache.evictAllForDictChange(existing.getDictCode());
            operationLog.update(updateDTO.getId(), existing.getDictCode())
                .record("system.operation.dict-item.update");
            return;
        }
        throw BizException.i18n("system.dict-item.builtin.update-forbidden");
    }

    /**
     * 批量删除当前工作区可写的字典项，只有平台管理员可以删除内置项，枚举仍声明的值不得删除
     *
     * @param ids 字典项 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    @BizTransactional
    public void remove(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }

        // 1. 处理当前工作区能查到的字典项
        List<SysDictItem> items = sysDictItemRepository.findByIds(ids);

        // 2. 批量读取所属字典，任何一项缺少可写的字典都拒绝整批删除
        Set<Long> dictIds = items.stream().map(SysDictItem::getDictId).collect(Collectors.toSet());
        Map<Long, SysDict> dicts = sysDictRepository.findByIds(dictIds).stream()
            .collect(Collectors.toMap(SysDict::getId, Function.identity()));
        items.forEach(item -> {
            SysDict parent = dicts.get(item.getDictId());
            if (parent == null) {
                throw BizException.i18n("common.row.not-accessible");
            }
            sysDictGuard.assertWritable(parent);
        });

        // 3. 内置项须由平台管理员删除，枚举仍声明的值也须保留
        items.stream().filter(SysDictItem::isBuiltin).findFirst().ifPresent(item -> {
            if (userGuard.isCurrentPlatformAdmin()) {
                return;
            }
            throw BizException.i18n("system.dict-item.builtin.delete-forbidden", item.getLabel());
        });

        items.stream().filter(item -> ContractEnumRegistry.contains(item.getDictCode(), item.getValue())).findFirst()
            .ifPresent(item -> {
                throw BizException.i18n("system.dict-item.enum-bound.delete-forbidden", item.getLabel());
            });

        // 4. 只删除本次查到且通过校验的字典项
        List<Long> existingIds = items.stream().map(SysDictItem::getId).toList();
        if (existingIds.isEmpty()) {
            return;
        }
        sysDictItemRepository.removeByIds(existingIds);

        // 5. 使按编码查询和全部字典项的缓存失效，后续读取时重新加载
        dictCache.evictChanged(items.stream().map(SysDictItem::getDictCode).toList());
        items.forEach(item -> operationLog.delete(item.getId(), item.getDictCode())
            .record("system.operation.dict-item.remove"));
    }

    /**
     * 校验绑定枚举的字典项保留原值，并保持枚举仍声明的值可用
     *
     * @param existing  库中的字典项
     * @param updateDTO 更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private void requireEnumValueKept(SysDictItem existing, SysDictItemUpdateDTO updateDTO) {
        if (!ContractEnumRegistry.isBound(existing.getDictCode())) {
            return;
        }

        if (!Objects.equals(existing.getValue(), updateDTO.getValue())) {
            throw BizException.i18n("system.dict-item.enum-bound.value-locked", existing.getLabel());
        }

        // 停用后全量字典接口不再返回该项，已有数据会显示为未知
        if (ContractEnumRegistry.contains(existing.getDictCode(), existing.getValue())
            && CommonStatus.DISABLED.matches(updateDTO.getStatus())) {
            throw BizException.i18n("system.dict-item.enum-bound.disable-forbidden", existing.getLabel());
        }
    }

    /**
     * 删除指定字典下的全部字典项，供调用方在同一事务内先删字典项再删字典，并在删除后清理缓存
     *
     * @param dictIds 字典 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @BizTransactional
    public void removeByDictIds(Collection<Long> dictIds) {
        sysDictItemRepository.removeByDictIds(dictIds);
    }

}
