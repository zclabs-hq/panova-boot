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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.api.enums.FileType;
import cn.zclabs.panova.modules.system.api.file.dto.FileRecordDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.application.dto.file.*;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.infrastructure.file.CheckedUpload;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileDO;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.Instant;

/**
 * 原件登记和公开展示的对象转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysFileAssembler {

    /**
     * 把领域状态转换为待持久化数据，不改变租户和审计字段
     *
     * @param entity 文件领域状态
     * @return {@link SysFileDO} 待写入或已读取的持久化状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    SysFileDO toDO(SysFile entity);

    /**
     * 把持久化状态转换为写用例使用的领域实体
     *
     * @param data 持久化文件状态
     * @return {@link SysFile} 有效的文件领域状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    SysFile toEntity(SysFileDO data);

    /**
     * 生成公开详情，不包含对象键或存储凭据
     *
     * @param data 持久化文件状态
     * @return {@link SysFileVO} 不含物理位置的文件详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    SysFileVO toVO(SysFileDO data);

    /**
     * 转换为跨模块公开的文件展示信息
     *
     * @param view 公开文件详情
     * @return {@link FileRecordDTO} 供所属业务展示的公开文件信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    FileRecordDTO toApi(SysFileVO view);

    /**
     * 将成功保存的原件、业务信息与当前身份组装为待登记实体
     *
     * @param object   存储成功的原件
     * @param dto      本次上传的参数
     * @param tenantId 当前工作区租户，平台为空
     * @param user     当前操作人
     * @return {@link SysFile} 待登记实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    default SysFile toNewEntity(StoredFileObjectDTO object, SysFileUploadDTO dto, Long tenantId, UserContext user) {
        return SysFile.builder()
            .originalName(object.originalName())
            .extension(object.extension())
            .mimeType(object.mimeType())
            .fileType(FileType.ofMime(object.mimeType()).getCode())
            .sizeBytes(object.size())
            .storageCode(object.storageCode())
            .objectKey(object.objectKey())
            .tenantId(tenantId)
            .businessModule(dto.businessModule())
            .businessType(dto.businessType())
            .businessId(dto.businessId())
            .businessNo(dto.businessNo())
            .category(dto.category())
            .createdAt(Instant.now())
            .createdBy(user.userId())
            .createdByName(user.realName())
            .version(SysFile.INITIAL_VERSION)
            .deleted(FlagUtils.toValue(false))
            .build();
    }

    /**
     * 用已读取的文件生成详情，不再查询数据库
     *
     * @param entity 已授权文件状态
     * @return {@link SysFileVO} 不含物理位置的详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    SysFileVO toVO(SysFile entity);

    /**
     * 生成合格文件的上传准备项
     *
     * @param index     批内序号，从 0 开始
     * @param checked   通过检查的文件
     * @param objectKey 直传时预先生成的对象键，后端接收时为空
     * @return {@link SysFileUploadPayloadDTO.Item} 记入上传任务的准备项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Mapping(target = "reason", ignore = true)
    SysFileUploadPayloadDTO.Item toUploadItem(int index, CheckedUpload checked, String objectKey);

    /**
     * 取上传准备项里记下的文件信息，用来核对已直传的对象
     *
     * @param item 准备阶段合格的文件
     * @return {@link CheckedUpload} 准备阶段通过检查的文件信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    CheckedUpload toCheckedUpload(SysFileUploadPayloadDTO.Item item);

    /**
     * 按上传准备项生成一个文件的上传结果
     *
     * @param item   上传准备项
     * @param fileId 登记后的文件 ID，失败时为空
     * @param reason 失败原因，成功时为空
     * @return {@link SysFileTaskResultDTO.File} 一个文件的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Mapping(target = "reason", source = "reason")
    SysFileTaskResultDTO.File toTaskFile(SysFileUploadPayloadDTO.Item item, Long fileId, String reason);

    /**
     * 按已登记的文件生成上传成功的结果
     *
     * @param index 批内序号
     * @param file  登记后的文件
     * @return {@link SysFileTaskResultDTO.File} 一个文件的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Mapping(target = "name", source = "file.originalName")
    @Mapping(target = "fileId", source = "file.id")
    @Mapping(target = "reason", ignore = true)
    SysFileTaskResultDTO.File toUploadedFile(int index, SysFileVO file);

    /**
     * 生成一个文件的打包结果
     *
     * @param index  打包顺序
     * @param item   待打包的文件
     * @param reason 未打包的原因，打包成功时为空
     * @return {@link SysFileTaskResultDTO.File} 一个文件的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    SysFileTaskResultDTO.File toZipFile(int index, SysFileZipPayloadDTO.Item item, String reason);

    /**
     * 生成待打包的文件，记下提交时的文件名
     *
     * @param file 待打包的文件
     * @return {@link SysFileZipPayloadDTO.Item} 记入打包任务的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Mapping(target = "fileId", source = "id")
    @Mapping(target = "name", source = "originalName")
    SysFileZipPayloadDTO.Item toZipItem(SysFile file);

    /**
     * 按上传任务生成直传文件的登记归属，文件名在逐个登记时补上
     *
     * @param task     上传任务
     * @param category 本批附件类型
     * @return {@link SysFileUploadDTO} 不含文件名的上传参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Mapping(target = "name", ignore = true)
    SysFileUploadDTO toUploadOwner(TaskExecutionDTO task, String category);

    /**
     * 取上传参数中的所属单据
     *
     * @param dto 上传参数
     * @return {@link SysFileOwnerDTO} 所属单据，不带单据时各字段为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    SysFileOwnerDTO toOwner(SysFileUploadDTO dto);

    /**
     * 取任务关联的单据，作为文件的所属单据
     *
     * @param task 任务快照
     * @return {@link SysFileOwnerDTO} 所属单据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    SysFileOwnerDTO toOwner(TaskExecutionDTO task);

    /**
     * 取提交任务时关联的单据，作为文件的所属单据
     *
     * @param request 提交任务的参数
     * @return {@link SysFileOwnerDTO} 所属单据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    SysFileOwnerDTO toOwner(TaskSubmitCommandDTO request);
}
