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

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.file.dto.FileRecordDTO;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;

/**
 * 跨模块文件接口实现，业务权限由调用方校验，文件数据范围豁免而租户隔离保留
 * 绑定类型的实例不经过 Spring 代理，须显式调用数据范围豁免方法
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
@Service
public class SysFileApiService implements SysFileApi {

    /**
     * 文件用例，各实例共用同一个事务代理
     */
    private final SysFileService sysFileService;

    /**
     * 文件对象转换
     */
    private final SysFileAssembler sysFileAssembler;

    /**
     * 已绑定的业务类型，Spring 管理的根实例为空
     */
    private final FileBusinessType type;

    /**
     * 本次上传的业务记录 ID，可为空
     */
    private final Long businessId;

    /**
     * 本次上传的业务单号，可为空
     */
    private final String businessNo;

    /**
     * Spring 使用的根实例，不绑定业务类型
     *
     * @param sysFileService   文件用例
     * @param sysFileAssembler 文件对象转换
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Autowired
    public SysFileApiService(SysFileService sysFileService, SysFileAssembler sysFileAssembler) {
        this(sysFileService, sysFileAssembler, null, null, null);
    }

    /**
     * 创建绑定业务信息的实例，共用同一个文件用例及其事务代理
     *
     * @param sysFileService   文件用例
     * @param sysFileAssembler 文件对象转换
     * @param type             业务类型，可为空
     * @param businessId       业务记录 ID，可为空
     * @param businessNo       业务单号，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private SysFileApiService(SysFileService sysFileService, SysFileAssembler sysFileAssembler,
                              FileBusinessType type, Long businessId, String businessNo) {
        this.sysFileService = sysFileService;
        this.sysFileAssembler = sysFileAssembler;
        this.type = type;
        this.businessId = businessId;
        this.businessNo = businessNo;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public SysFileApi module(FileBusinessType type) {
        if (type == null) {
            throw new IllegalArgumentException("文件业务类型不能为空");
        }
        return new SysFileApiService(sysFileService, sysFileAssembler, type, null, null);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public SysFileApi business(Long id, String number) {
        return new SysFileApiService(sysFileService, sysFileAssembler, type, id, number);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public FileRecordDTO create(Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            return create(file.getFileName().toString(), input);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public FileRecordDTO create(String name, byte[] content) {
        return create(name, new ByteArrayInputStream(content));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public FileRecordDTO create(String name, InputStream input) {
        SysFileUploadDTO upload = SysFileUploadDTO.builder()
            .name(name)
            .businessModule(type != null ? type.module() : null)
            .businessType(type != null ? type.type() : null)
            .businessId(businessId)
            .businessNo(businessNo)
            .build();
        return DataScopeContextHolder.callUnscoped(() -> sysFileAssembler.toApi(sysFileService.create(upload, input)));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public FileRecordDTO getById(Long id) {
        return DataScopeContextHolder.callUnscoped(() -> sysFileAssembler.toApi(sysFileService.getById(id)));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Override
    public FileContentDTO getContent(Long id, String range) {
        return DataScopeContextHolder.callUnscoped(() -> sysFileService.getContent(id, range));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public void remove(List<Long> ids) {
        DataScopeContextHolder.runUnscoped(() -> sysFileService.remove(null, ids));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Override
    public void unbind(Long id, Integer version) {
        DataScopeContextHolder.runUnscoped(() -> sysFileService.unbind(id, version));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Override
    public void unbindExcept(Long businessId, Collection<Long> keepIds) {
        FileBusinessType bound = requireType();
        DataScopeContextHolder.runUnscoped(() -> sysFileService.unbindExcept(bound, businessId, keepIds));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public List<FileRecordDTO> list(Long businessId) {
        FileBusinessType bound = requireType();
        return DataScopeContextHolder.callUnscoped(() -> sysFileService
            .listByBusiness(bound.module(), bound.type(), businessId)
            .stream()
            .map(sysFileAssembler::toApi)
            .toList());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Override
    public List<FileRecordDTO> listByBusinessIds(Collection<Long> businessIds) {
        FileBusinessType bound = requireType();
        if (ObjectUtils.isEmpty(businessIds)) {
            return List.of();
        }
        return DataScopeContextHolder.callUnscoped(() -> sysFileService
            .listByBusinessIds(bound.module(), bound.type(), businessIds)
            .stream()
            .map(sysFileAssembler::toApi)
            .toList());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Override
    public void bind(Long id, Long businessId, String businessNo, Integer version) {
        FileBusinessType bound = requireType();
        DataScopeContextHolder.runUnscoped(
            () -> sysFileService.bind(id, bound, businessId, businessNo, version));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Override
    public void onBusinessRemoved(List<Long> businessIds) {
        FileBusinessType bound = requireType();
        DataScopeContextHolder.runUnscoped(() -> sysFileService.onBusinessRemoved(bound, businessIds));
    }

    /**
     * 按业务操作前确认已绑定类型；未绑定属于调用方编码错误
     *
     * @return {@link FileBusinessType} 已绑定的业务类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private FileBusinessType requireType() {
        if (type == null) {
            throw new IllegalStateException("未指定文件业务类型，请先调用 module(...)");
        }
        return type;
    }
}
