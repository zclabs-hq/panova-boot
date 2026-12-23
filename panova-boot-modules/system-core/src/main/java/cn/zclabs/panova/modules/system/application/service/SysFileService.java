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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeUnscoped;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteGuard;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.FileRemovePolicy;
import cn.zclabs.panova.modules.system.api.enums.FileType;
import cn.zclabs.panova.modules.system.api.enums.FileUploadMode;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.*;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.controller.vo.file.*;
import cn.zclabs.panova.modules.system.domain.constants.SystemDataResources;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.model.FilePurgeBatchResult;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.setting.FileUploadSetting;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.infrastructure.file.*;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileShareLinkDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileUploadRulesDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import com.google.common.collect.Lists;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 管理文件及其单据关联，提供上传、读取、分享、打包和清理
 * 单据文件按 {@link FileAccessGuard} 校验关联及单据权限，独立文件按自身数据范围校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysFileService {

    /**
     * sys_file.business_module 列长度
     */
    private static final int MODULE_MAX_LENGTH = 32;

    /**
     * sys_file.business_type 列长度
     */
    private static final int TYPE_MAX_LENGTH = 64;

    /**
     * sys_file.business_no 列长度
     */
    private static final int BUSINESS_NO_MAX_LENGTH = 128;

    /**
     * 直传预签名地址的有效期
     */
    private static final Duration PRESIGNED_UPLOAD_TTL = Duration.ofHours(1);

    /**
     * 任务结果和导出成品允许使用的格式，大小由各生成流程控制
     */
    private static final FileUploadRulesDTO TASK_RESULT_RULES =
        new FileUploadRulesDTO(Set.of("zip", "html", "docx", "xlsx", "pdf", "csv"), Long.MAX_VALUE);

    /**
     * 手写签名的写入规则，只接受 PNG，不受工作区上传设置影响
     */
    private static final FileUploadRulesDTO SIGNATURE_RULES = new FileUploadRulesDTO(Set.of(SystemFileTypes.SIGNATURE_EXTENSION),
        SystemFileTypes.SIGNATURE_MAX_BYTES);

    /**
     * 打包时复制原件的缓冲区大小
     */
    private static final int ZIP_BUFFER_SIZE = 64 * 1024;

    private final SysFileRepository sysFileRepository;
    private final SysTenantRepository sysTenantRepository;

    private final SysSettingValueService sysSettingValueService;
    private final SysTenantQuotaService sysTenantQuotaService;

    private final OperationLogRecorder operationLog;

    private final SysFileAssembler sysFileAssembler;

    private final DataScopeWriteGuard dataScopeWriteGuard;
    private final FileAccessGuard fileAccessGuard;

    private final FileStorageRegistry fileStorageRegistry;

    private final FileObjectStorage fileObjectStorage;

    private final FileProperties fileProperties;

    /**
     * 在当前工作区和数据范围内分页查询文件
     *
     * @param query 普通筛选条件和分页
     * @return {@link RPage} 按创建时间倒序的分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public RPage<SysFileVO> page(SysFileQueryDTO query) {
        return sysFileRepository.findPage(query);
    }

    /**
     * 按分类和存储统计当前可见的有效文件；只统计文件记录，不代表磁盘容量
     *
     * @return {@link List} 每个分类与存储组合的数量和字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public List<SysFileOverviewVO> getOverview() {
        return sysFileRepository.findOverview();
    }

    /**
     * 返回未删除的存储配置及分享时长上限，包含已停用的配置，不含路径、地址或凭据
     *
     * @return {@link List} 存储选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public List<SysFileStorageOptionVO> listStorageOptions() {
        return fileStorageRegistry.listOptions(uploadRules().maxShareSeconds());
    }

    /**
     * 返回当前可见文件中出现过的来源编码，显示名称由前端按 file_business_source 字典翻译
     *
     * @return {@link List} 来源编码（模块:类型 或 模块）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public List<String> listBusinessSources() {
        return sysFileRepository.findBusinessSources();
    }

    /**
     * 读取文件详情，不包含对象键等存储位置
     *
     * @param id 文件 ID
     * @return {@link SysFileVO} 文件详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public SysFileVO getById(Long id) {
        SysFile file = getAvailableFile(id);
        return sysFileAssembler.toVO(file);
    }

    /**
     * 保存原件并登记文件记录；所在事务回滚时删除本次写入的原件
     *
     * @param dto   文件名及可选的业务信息
     * @param input 原件流，由调用方关闭
     * @return {@link SysFileVO} 登记后的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysFileVO create(SysFileUploadDTO dto, InputStream input) {
        return createFile(dto, input, null);
    }

    /**
     * 使用租户指定或平台默认存储上传文件，可关联有写权限的单据
     * 附件类型须属于该业务，附件上传日志在事务提交后写入
     *
     * @param dto   文件名、附件类型及可选的所属单据
     * @param input 原件流，由调用方关闭
     * @return {@link SysFileVO} 登记后的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysFileVO upload(SysFileUploadDTO dto, InputStream input) {
        // 1. 检查单据写权限和附件类型
        SysFileOwnerDTO owner = sysFileAssembler.toOwner(dto);
        SysFileUploadDTO checkedDTO = dto.toBuilder()
            .category(fileAccessGuard.checkCategory(fileAccessGuard.checkWrite(owner), dto.category()))
            .build();

        // 2. 保存原件并登记文件
        SysFileVO file = callWithAccess(owner, () -> createFile(checkedDTO, input, null));

        // 3. 带单据时写附件上传日志
        if (FileAccessGuard.hasBusiness(owner)) {
            Map<Long, String> uploaded = Map.of(file.getId(), file.getOriginalName());
            operationLog.fileUpload(owner.businessId(), file.getBusinessNo(), uploaded)
                .record("system.operation.attachment.upload", 1);
        }
        return file;
    }

    /**
     * 保存后台任务结果，归属 system:task:任务 ID，不检查用户上传所用的扩展名和单文件大小限制
     *
     * @param taskId 任务 ID
     * @param name   结果文件名，使用任务支持的扩展名
     * @param input  结果文件流，由调用方关闭
     * @return {@link SysFileVO} 登记后的结果文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @BizTransactional
    public SysFileVO createTaskResult(Long taskId, String name, InputStream input) {
        SysFileUploadDTO dto = SysFileUploadDTO.builder()
            .name(name)
            .businessModule(SystemFileTypes.TASK_RESULT.module())
            .businessType(SystemFileTypes.TASK_RESULT.type())
            .businessId(taskId)
            .build();
        // 结果归属任务，文件管理的写入范围不参与订单导出授权
        return DataScopeContextHolder.callUnscoped(() -> createFile(dto, input, TASK_RESULT_RULES));
    }

    /**
     * 保存用户的手写签名，归属 system:signature:用户 ID
     * <p>
     * 签名统一存放在平台工作区，切换租户后仍是同一份；本人身份由调用方确认，不再检查文件数据范围
     *
     * @param userId  签名所属的用户 ID
     * @param content PNG 图片内容
     * @return {@link SysFileVO} 登记后的签名文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysFileVO createSignature(Long userId, byte[] content) {
        SysFileUploadDTO dto = SysFileUploadDTO.builder()
            .name(SystemFileTypes.SIGNATURE_FILE_NAME)
            .businessModule(SystemFileTypes.SIGNATURE.module())
            .businessType(SystemFileTypes.SIGNATURE.type())
            .businessId(userId)
            .build();
        return UserContextHolder.callInPlatform(() -> DataScopeContextHolder.callUnscoped(
            () -> createFile(dto, new ByteArrayInputStream(content), SIGNATURE_RULES)));
    }

    /**
     * 保存原件并登记文件记录，供上传和任务结果共用
     *
     * @param dto   文件名及可选的业务信息
     * @param input 原件流，由调用方关闭
     * @param rules 指定的写入规则；为空时按当前工作区的上传设置
     * @return {@link SysFileVO} 登记后的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private SysFileVO createFile(SysFileUploadDTO dto, InputStream input, FileUploadRulesDTO rules) {
        // 1. 写入存储前先检查身份、事务和数据范围
        UserContext user = UserContextHolder.require();
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("文件登记需要事务");
        }
        SysFileUploadDTO checkedDTO = prepareUploadDTO(dto, user);
        Long tenantId = UserContextHolder.tenantId();

        // 2. 按租户配置选择存储和上传规则，保存文件，并设置事务回滚时的文件删除操作
        var source = new FileObjectWriter.UploadSource(checkedDTO.name(), checkedDTO.businessNo(), input);
        StoredFileObjectDTO object = rules == null
            ? fileObjectStorage.store(uploadStorage(tenantId), sysSettingValueService.getFileUploadSetting(tenantId),
            tenantId, source)
            : fileObjectStorage.storeGenerated(uploadStorage(tenantId), rules, tenantId, source);
        registerRollbackCleanup(object);

        // 3. 登记前锁住租户重新检查，超额时沿用回滚清理；任务临时结果不计入空间
        if (!SystemFileTypes.TASK_RESULT.module().equals(checkedDTO.businessModule())
            || !SystemFileTypes.TASK_RESULT.type().equals(checkedDTO.businessType())) {
            sysTenantQuotaService.assertFileIncrease(tenantId, object.size());
        }
        SysFile file = sysFileAssembler.toNewEntity(object, checkedDTO, tenantId, user);
        sysFileRepository.save(file);
        return sysFileAssembler.toVO(file);
    }

    /**
     * 准备一批附件上传：按当前工作区的上传存储决定上传方式，逐个按上传规则检查；直传时生成对象键和预签名地址
     * <p>
     * 不合格的文件带上原因返回，不影响同批其他文件；业务权限和附件类型由调用方检查
     *
     * @param files      本批文件
     * @param businessNo 业务单号，用于对象文件名，可为空
     * @param category   已核对的附件类型，可为空
     * @return {@link SysFileUploadPreparationDTO} 上传任务的输入和返回给浏览器的逐个结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public SysFileUploadPreparationDTO prepareUploads(List<SysFileUploadItemDTO> files, String businessNo,
                                                      String category) {
        // 1. 检查身份和数据范围，按租户配置选择存储和上传规则
        UserContext user = UserContextHolder.require();
        dataScopeWriteGuard.assertCreatable(SystemDataResources.FILE, user.userId(), null, null);
        Long tenantId = UserContextHolder.tenantId();
        SysTenant tenant = tenantId == null ? null : sysTenantRepository.findById(tenantId);
        FileStorage storage = uploadStorageFor(tenant);
        FileUploadSetting setting = sysSettingValueService.getFileUploadSetting(tenantId);
        FileUploadMode mode = storage.directUpload() ? FileUploadMode.PRESIGNED_PUT : FileUploadMode.SERVER;
        String checkedNo = normalizeBusinessField(businessNo, BUSINESS_NO_MAX_LENGTH);
        Instant now = Instant.now();

        // 2. 逐个检查；直传时为合格文件生成对象键和预签名地址，对象键记入任务，地址只返回浏览器
        List<SysFileUploadPayloadDTO.Item> items = new ArrayList<>(files.size());
        List<SysFileUploadPrepareVO.Item> results = new ArrayList<>(files.size());
        SysTenantQuotaService.FileCapacity capacity = null;
        for (int index = 0; index < files.size(); index++) {
            SysFileUploadItemDTO file = files.get(index);
            try {
                CheckedUpload checked = fileObjectStorage.checkUpload(setting, file.name(), file.size());
                if (tenantId != null) {
                    if (capacity == null) {
                        capacity = sysTenantQuotaService.fileCapacity(tenant);
                    }
                    capacity.check(checked.size());
                }
                PresignedUpload presigned = mode == FileUploadMode.PRESIGNED_PUT
                    ? fileObjectStorage.presignPut(storage, tenantId, checked, checkedNo, PRESIGNED_UPLOAD_TTL)
                    : null;

                items.add(sysFileAssembler.toUploadItem(index, checked, presigned == null ? null : presigned.objectKey()));
                results.add(presigned == null
                    ? SysFileUploadPrepareVO.Item.builder().index(index).headers(Map.of()).build()
                    : SysFileUploadPrepareVO.Item.builder().index(index).url(presigned.request().url())
                    .headers(presigned.request().headers()).build());
            } catch (BizException ex) {
                String reason = I18nUtils.getMessage(ex);
                items.add(SysFileUploadPayloadDTO.Item.builder().index(index).name(file.name()).size(file.size())
                    .reason(reason).build());
                results.add(SysFileUploadPrepareVO.Item.builder().index(index).headers(Map.of()).reason(reason).build());
            }
        }

        // 3. 任务保存对象键，浏览器响应提供上传地址、请求头和错误信息
        SysFileUploadPayloadDTO payload = SysFileUploadPayloadDTO.builder()
            .mode(mode)
            .storageCode(storage.code())
            .category(category)
            .preparedAt(now)
            .items(items)
            .build();
        return SysFileUploadPreparationDTO.builder()
            .payload(payload)
            .files(results)
            .expiresAt(mode == FileUploadMode.PRESIGNED_PUT ? now.plus(PRESIGNED_UPLOAD_TTL) : null)
            .build();
    }

    /**
     * 核对一个已直传的对象；不通过时尝试删除对象，删除失败则记录日志
     * <p>
     * 不加事务：核对失败抛出的异常不会把调用方的事务标记为回滚
     *
     * @param storageCode 对象所在存储
     * @param item        准备阶段合格的文件
     * @return {@link StoredFileObjectDTO} 可以登记的原件
     * @throws BizException 对象不存在、长度不符或文件头与扩展名不符时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public StoredFileObjectDTO verifyUploaded(String storageCode, SysFileUploadPayloadDTO.Item item) {
        CheckedUpload checked = sysFileAssembler.toCheckedUpload(item);
        try {
            return fileObjectStorage.verifyUploaded(storageCode, item.objectKey(), checked);
        } catch (BizException ex) {
            fileObjectStorage.deleteQuietly(storageCode, item.objectKey());
            throw ex;
        }
    }

    /**
     * 登记已核对的直传原件；所在事务回滚时不删除对象，由上传任务到期清理处理
     *
     * @param object 已核对的原件
     * @param dto    业务信息和附件类型
     * @return {@link SysFileVO} 登记后的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysFileVO registerUploaded(StoredFileObjectDTO object, SysFileUploadDTO dto) {
        UserContext user = UserContextHolder.require();
        SysFileUploadDTO checkedDTO = prepareUploadDTO(dto, user);
        sysTenantQuotaService.assertFileIncrease(UserContextHolder.tenantId(), object.size());
        SysFile file = sysFileAssembler.toNewEntity(object, checkedDTO, UserContextHolder.tenantId(), user);
        sysFileRepository.save(file);
        return sysFileAssembler.toVO(file);
    }

    /**
     * 按数据范围校验文件创建权限，并按列长上限规范化业务模块、类型和单号
     *
     * @param dto  上传参数
     * @param user 当前登录用户上下文
     * @return {@link SysFileUploadDTO} 规范化后的上传参数
     * @throws BizException 无文件创建权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private SysFileUploadDTO prepareUploadDTO(SysFileUploadDTO dto, UserContext user) {
        dataScopeWriteGuard.assertCreatable(SystemDataResources.FILE, user.userId(), null, null);
        return dto.toBuilder()
            .businessModule(normalizeBusinessField(dto.businessModule(), MODULE_MAX_LENGTH))
            .businessType(normalizeBusinessField(dto.businessType(), TYPE_MAX_LENGTH))
            .businessNo(normalizeBusinessField(dto.businessNo(), BUSINESS_NO_MAX_LENGTH))
            .build();
    }

    /**
     * 清理上传任务中未登记的对象，已登记文件不受影响
     * 全部对象处理完后汇总删除异常，由清理任务保留到期时间重试
     *
     * @param storageCode 对象所在存储
     * @param objectKeys  上传任务记下的对象键
     * @param since       只核对此时刻及之后登记的文件
     * @return {@code int} 删除的对象数
     * @throws IllegalStateException 有未登记的对象删除失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public int removeUnregisteredObjects(String storageCode, List<String> objectKeys, Instant since) {
        // 1. 不受当前用户数据范围限制，先排除已经登记的对象
        Set<String> registered = DataScopeContextHolder.callUnscoped(
            () -> sysFileRepository.findRegisteredKeys(storageCode, objectKeys, since));

        // 2. 逐个删除剩余对象，单项失败不阻止后续清理
        int removed = 0;
        int failed = 0;
        for (String key : objectKeys) {
            if (registered.contains(key)) {
                continue;
            }
            if (fileObjectStorage.deleteQuietly(storageCode, key)) {
                removed++;
            } else {
                failed++;
            }
        }

        // 3. 全部尝试后再汇总失败，让到期清理任务保留任务并重试
        if (failed > 0) {
            throw new IllegalStateException("未登记对象删除失败 %d 个, storageCode=%s".formatted(failed, storageCode));
        }
        return removed;
    }

    /**
     * 新上传文件优先使用租户指定的存储；平台上传或租户未指定时，使用平台默认存储
     * 租户指定的存储已停用时直接报错，不自动改用默认存储
     *
     * @param tenantId 当前租户，平台为 null
     * @return {@link FileStorage} 可接收上传的存储
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private FileStorage uploadStorage(Long tenantId) {
        SysTenant tenant = tenantId == null ? null : sysTenantRepository.findById(tenantId);
        return uploadStorageFor(tenant);
    }

    /**
     * 按已读取的租户选择存储，未指定时使用默认存储
     *
     * @param tenant 当前租户，平台为空
     * @return {@link FileStorage} 可接收上传的存储
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private FileStorage uploadStorageFor(SysTenant tenant) {
        String tenantStorage = tenant == null ? null : tenant.getFileStorageCode();
        return tenantStorage == null ? fileStorageRegistry.getDefault() : fileStorageRegistry.getUploadable(tenantStorage);
    }

    /**
     * 当前工作区生效的上传规则
     *
     * @return {@link FileUploadSetting} 平台规则叠加当前租户的覆盖值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private FileUploadSetting uploadRules() {
        return sysSettingValueService.getFileUploadSetting(UserContextHolder.tenantId());
    }

    /**
     * 把文件关联到业务记录，校验文件状态与版本号，已删除的文件不能关联
     *
     * @param id         文件 ID
     * @param type       文件所属的业务类型
     * @param businessId 业务记录 ID
     * @param businessNo 业务单号，可为空
     * @param version    文件版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @BizTransactional
    public void bind(Long id, FileBusinessType type, Long businessId, String businessNo, Integer version) {
        SysFile file = requireBindableFile(id, version);
        file.bind(normalizeBusinessField(type.module(), MODULE_MAX_LENGTH),
            normalizeBusinessField(type.type(), TYPE_MAX_LENGTH), businessId,
            normalizeBusinessField(businessNo, BUSINESS_NO_MAX_LENGTH), UserContextHolder.require());
        sysFileRepository.updateBinding(file);
    }

    /**
     * 解除文件的业务关联，文件保留为独立文件，校验文件状态与版本号
     *
     * @param id      文件 ID
     * @param version 文件版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @BizTransactional
    public void unbind(Long id, Integer version) {
        SysFile file = requireBindableFile(id, version);
        file.unbind(UserContextHolder.require());
        sysFileRepository.updateBinding(file);
    }

    /**
     * 读取待绑定或解绑的文件并校验状态与版本号，更新时仓储按版本再核对一次
     *
     * @param id      文件 ID
     * @param version 文件版本号
     * @return {@link SysFile} 校验通过的有效文件
     * @throws BizException 文件不存在、已删除或版本不一致时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private SysFile requireBindableFile(Long id, Integer version) {
        SysFile file = checkAvailable(
            DataScopeContextHolder.callWithWriteRules(() -> sysFileRepository.findById(id)));
        file.assertVersion(version);
        return file;
    }

    /**
     * 将当前用户在本工作区上传且未关联的有效文件设为单据唯一文件，并逻辑删除旧文件
     * 业务权限由调用方校验
     *
     * @param type       业务类型
     * @param businessId 业务记录 ID
     * @param fileId     新文件 ID
     * @throws BizException 新文件不存在、已删除、已关联业务或不是当前用户上传时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @BizTransactional
    public void replaceBusinessFile(FileBusinessType type, Long businessId, Long fileId) {
        // 1. 查出新文件并确认是本人上传且未绑定业务，更新时校验版本号
        UserContext user = UserContextHolder.require();
        SysFile file = sysFileRepository.findById(fileId);
        if (!isAvailable(file) || !file.isUnbound() || !Objects.equals(file.getCreatedBy(), user.userId())) {
            throw BizException.i18n("file.business-file.invalid");
        }

        // 2. 逻辑删除该记录原有的文件，再绑定新文件
        removeByBusiness(type.module(), type.type(), List.of(businessId));
        file.bind(type.module(), type.type(), businessId, null, user);
        sysFileRepository.updateBinding(file);
    }

    /**
     * 单据文件弹框打开时的选项：该业务声明的附件类型，以及上传和打包上限；要求能读取所属单据
     *
     * @param owner 所属单据
     * @return {@link SysFileOptionsVO} 弹框选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public SysFileOptionsVO getOptions(SysFileOwnerDTO owner) {
        FileBusinessType businessType = fileAccessGuard.checkRead(owner);
        List<SysFileOptionsVO.Category> categories = businessType.categories().stream()
            .map(category -> SysFileOptionsVO.Category.builder()
                .name(category.name())
                .displayName(I18nUtils.getMessageOrDefault(businessType.categoryNameKey(category), category.name()))
                .build())
            .toList();
        FileUploadSetting setting = uploadRules();
        return SysFileOptionsVO.builder()
            .categories(categories)
            .maxSizeMb(setting.maxSizeMb())
            .maxFiles(SysFileUploadPrepareDTO.MAX_FILES)
            .zipMaxFiles(setting.zipMaxFiles())
            .zipMaxSizeMb(setting.zipMaxSizeMb())
            .build();
    }

    /**
     * 列出单据当前有效的文件，要求能读取该单据；读到后不再受文件管理的数据范围限制
     *
     * @param owner 所属单据
     * @return {@link List} 该单据的有效文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public List<SysFileVO> listByBusiness(SysFileOwnerDTO owner) {
        fileAccessGuard.checkRead(owner);
        return DataScopeContextHolder.callUnscoped(
            () -> listByBusiness(owner.businessModule(), owner.businessType(), owner.businessId()));
    }

    /**
     * 列出业务记录的有效文件，业务权限由调用方检查，供对外接口使用
     *
     * @param module     业务模块
     * @param type       业务类型
     * @param businessId 业务记录 ID
     * @return {@link List} 该业务记录的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public List<SysFileVO> listByBusiness(String module, String type, Long businessId) {
        String checkedModule = normalizeBusinessField(module, MODULE_MAX_LENGTH);
        String checkedType = normalizeBusinessField(type, TYPE_MAX_LENGTH);
        if (checkedType == null || businessId == null) {
            throw BizException.i18n("file.business.invalid");
        }
        return sysFileRepository.findByBusiness(checkedModule, checkedType, businessId);
    }

    /**
     * 一次列出多条业务记录的有效文件，业务权限由调用方检查，供对外接口使用
     *
     * @param module      业务模块
     * @param type        业务类型
     * @param businessIds 业务记录 ID，不能为空
     * @return {@link List} 这些业务记录的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public List<SysFileVO> listByBusinessIds(String module, String type, Collection<Long> businessIds) {
        String checkedModule = normalizeBusinessField(module, MODULE_MAX_LENGTH);
        String checkedType = normalizeBusinessField(type, TYPE_MAX_LENGTH);
        if (checkedType == null || ObjectUtils.isEmpty(businessIds)) {
            throw BizException.i18n("file.business.invalid");
        }
        return sysFileRepository.findByBusinessIds(checkedModule, checkedType, businessIds);
    }

    /**
     * 读取一批要打包的文件并检查打包上限，按请求顺序返回；任一文件不存在、已删除或不属于该单据时整批拒绝
     *
     * @param owner 所属单据，带单据 ID 时要求能读取该单据
     * @param ids   文件 ID，重复 ID 会合并
     * @return {@link List} 可以打包的有效文件
     * @throws BizException 文件数或总大小超过上传设置的打包上限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public List<SysFile> listZipFiles(SysFileOwnerDTO owner, List<Long> ids) {
        UserContextHolder.require();
        fileAccessGuard.checkRead(owner);
        FileUploadSetting setting = uploadRules();
        List<Long> distinctIds = ids.stream().distinct().toList();
        if (distinctIds.size() > setting.zipMaxFiles()) {
            throw BizException.i18n("file.zip.too-many", String.valueOf(setting.zipMaxFiles()));
        }

        // 1. 整批文件都须有效，带单据时还须属于该单据
        Map<Long, SysFile> found = callWithAccess(owner, () -> sysFileRepository.findAllById(distinctIds)).stream()
            .collect(Collectors.toMap(SysFile::getId, Function.identity()));
        List<SysFile> files = distinctIds.stream().map(found::get).map(SysFileService::checkAvailable).toList();
        files.forEach(file -> fileAccessGuard.checkAttached(file, owner));

        // 2. 总大小按原件计算，zip 压缩后通常更小
        long totalBytes = files.stream().mapToLong(SysFile::getSizeBytes).sum();
        if (totalBytes > setting.zipMaxSizeBytes()) {
            throw BizException.i18n("file.zip.too-large", String.valueOf(setting.zipMaxSizeMb()));
        }
        return files;
    }

    /**
     * 按已校验的任务输入打包，不再按用户数据范围过滤
     * 已删除、已移出单据或无法打开的文件逐项失败；复制途中读写失败则终止整批，避免残缺 zip
     *
     * @param owner    所属单据，执行时仍须挂在该单据上
     * @param tenantId 文件应属的工作区，平台为 null
     * @param items    待打包的文件
     * @param target   zip 写入的位置
     * @param onEntry  每处理完一个文件时调用，参数为已成功和已失败的数量
     * @param onChunk  复制原件时每读一段调用一次，用于刷新心跳
     * @return {@link List} 逐个文件的结果
     * @throws IOException 写入 zip 或读取原件失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    public List<SysFileTaskResultDTO.File> writeZip(SysFileOwnerDTO owner, Long tenantId,
                                                    List<SysFileZipPayloadDTO.Item> items, Path target,
                                                    BiConsumer<Integer, Integer> onEntry, Runnable onChunk)
        throws IOException {
        List<SysFileTaskResultDTO.File> results = new ArrayList<>(items.size());
        Set<String> usedNames = new HashSet<>();
        int succeeded = 0;
        int failed = 0;

        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(target)),
            StandardCharsets.UTF_8)) {
            // 按输入顺序打包，校验失败只记录该文件的原因，读写异常仍会终止整批
            for (int index = 0; index < items.size(); index++) {
                SysFileZipPayloadDTO.Item item = items.get(index);
                String reason = writeZipEntry(owner, tenantId, item, zip, usedNames, onChunk);
                results.add(sysFileAssembler.toZipFile(index, item, reason));
                if (reason == null) {
                    succeeded++;
                } else {
                    failed++;
                }

                // 每项处理结束后上报累计结果，供任务更新进度
                onEntry.accept(succeeded, failed);
            }
        }

        return results;
    }

    /**
     * 写入一个文件
     *
     * @param owner     所属单据
     * @param tenantId  文件应属的工作区
     * @param item      待打包的文件
     * @param zip       zip 输出流
     * @param usedNames 已用的条目名，小写比较
     * @param onChunk   复制过程中刷新心跳
     * @return {@link String} 失败原因；写入成功时为空
     * @throws IOException 写入或读取原件失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private String writeZipEntry(SysFileOwnerDTO owner, Long tenantId, SysFileZipPayloadDTO.Item item,
                                 ZipOutputStream zip, Set<String> usedNames, Runnable onChunk) throws IOException {
        // 1. 重新确认文件仍有效且属于该单据，不再依赖任务提交时的旧状态
        SysFile file = DataScopeContextHolder.callUnscoped(() -> getInternalFile(item.fileId(), tenantId));
        if (file == null || !file.isAttachedTo(owner.businessModule(), owner.businessType(), owner.businessId())) {
            return I18nUtils.getMessage("file.zip.skipped");
        }

        // 2. 打开失败只跳过当前文件，返回可展示的失败原因
        FileContentDTO content;
        try {
            content = openInternal(file);
        } catch (BizException ex) {
            log.warn("打包时原件无法读取: fileId={}, reason={}", file.getId(), ex.getMessageKey());
            return I18nUtils.getMessage(ex);
        }

        // 3. 原件打开后写入 ZIP，复制期间的读写错误向上抛出，终止整批
        try (content) {
            zip.putNextEntry(new ZipEntry(zipEntryName(file.getOriginalName(), usedNames)));
            copy(content.stream(), zip, onChunk);
            zip.closeEntry();
        }
        return null;
    }

    /**
     * 生成不重复的条目名：去掉路径分隔符，同名文件依次加“ (2)”“ (3)”
     *
     * @param originalName 原始文件名
     * @param usedNames    已用的条目名，小写比较，调用后加入本次的名称
     * @return {@link String} 条目名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    static String zipEntryName(String originalName, Set<String> usedNames) {
        String safe = originalName.replace(Chars.SLASH, Chars.UNDERSCORE).replace(Chars.BACKSLASH, Chars.UNDERSCORE);
        int dot = safe.lastIndexOf(Chars.DOT);
        String stem = dot > 0 ? safe.substring(0, dot) : safe;
        String extension = dot > 0 ? safe.substring(dot) : Chars.EMPTY;
        String candidate = safe;
        for (int copy = 2; !usedNames.add(candidate.toLowerCase(Locale.ROOT)); copy++) {
            candidate = "%s (%d)%s".formatted(stem, copy, extension);
        }
        return candidate;
    }

    /**
     * 复制原件到 zip 条目，每读一段调用一次心跳，心跳本身由调用方按间隔节流
     *
     * @param input   原件流
     * @param output  zip 输出流
     * @param onChunk 心跳
     * @throws IOException 读写失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static void copy(InputStream input, OutputStream output, Runnable onChunk) throws IOException {
        byte[] buffer = new byte[ZIP_BUFFER_SIZE];
        for (int read = input.read(buffer); read >= 0; read = input.read(buffer)) {
            output.write(buffer, 0, read);
            onChunk.run();
        }
    }

    /**
     * 批量逻辑删除文件，原件由清理任务删除
     * 单据文件须全部属于可写单据并按单据记日志，独立文件按文件写权限校验并逐个记日志
     *
     * @param owner 所属单据，可为空
     * @param ids   文件 ID；重复 ID 会合并，不能为空或超过批量上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @BizTransactional
    public void remove(SysFileOwnerDTO owner, List<Long> ids) {
        // 1. 检查单据写权限，锁定并逻辑删除整批文件
        fileAccessGuard.checkWrite(owner);
        List<SysFile> removed = callWithAccess(owner,
            () -> removeFiles(ids, file -> fileAccessGuard.checkAttached(file, owner)));
        Map<Boolean, List<SysFile>> byAttached = removed.stream()
            .collect(Collectors.partitioningBy(file -> file.getBusinessId() != null));

        // 2. 附件按单据合并为一条附件删除日志，单据的操作记录据此显示
        byAttached.get(true).stream()
            .collect(Collectors.groupingBy(SysFile::getBusinessId, LinkedHashMap::new, Collectors.toList()))
            .forEach((businessId, files) -> operationLog.fileRemove(businessId, files.getFirst().getBusinessNo(),
                    files.stream().collect(Collectors.toMap(SysFile::getId, SysFile::getOriginalName,
                        (left, _) -> left, LinkedHashMap::new)))
                .record("system.operation.attachment.remove", files.size()));

        // 3. 未关联单据的文件按文件记录
        byAttached.get(false).forEach(file -> operationLog.delete(file.getId(), null)
            .record("system.operation.file.remove"));
    }

    /**
     * 文件操作日志关联的对象：附件记到所属单据，单据的操作记录据此显示；其余文件记到文件本身
     *
     * @param file 文件
     * @return {@link Long} 单据 ID 或文件 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static Long logBizId(SysFile file) {
        return Objects.requireNonNullElse(file.getBusinessId(), file.getId());
    }

    /**
     * 逻辑删除一批业务记录的全部附件，在 {@link #onBusinessRemoved} 的事务中执行
     *
     * @param module      业务模块
     * @param type        业务类型
     * @param businessIds 本批业务记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private void removeByBusiness(String module, String type, List<Long> businessIds) {
        assertBatch(businessIds);
        String checkedModule = normalizeBusinessField(module, MODULE_MAX_LENGTH);
        String checkedType = normalizeBusinessField(type, TYPE_MAX_LENGTH);
        if (checkedType == null) {
            throw BizException.i18n("file.business.invalid");
        }
        List<SysFile> files = sysFileRepository.findBusinessFiles(checkedModule, checkedType, businessIds);
        if (files.isEmpty()) {
            return;
        }

        markDeleted(files);
    }

    /**
     * 解除业务记录中不再引用的附件，文件保留；查出待解绑文件后按版本号条件更新，业务权限由调用方检查
     *
     * @param type       业务类型
     * @param businessId 业务记录 ID
     * @param keepIds    保留关联的文件 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @BizTransactional
    public void unbindExcept(FileBusinessType type, Long businessId, Collection<Long> keepIds) {
        List<SysFile> files = sysFileRepository.findBusinessFiles(type.module(), type.type(), List.of(businessId))
            .stream()
            .filter(file -> !keepIds.contains(file.getId()))
            .toList();
        if (files.isEmpty()) {
            return;
        }
        UserContext user = UserContextHolder.require();
        files.forEach(file -> file.unbind(user));
        sysFileRepository.unbindAll(files);
    }

    /**
     * 按业务类型的 {@link FileBusinessType#removePolicy()} 保留或批量逻辑删除附件
     *
     * @param type        业务类型
     * @param businessIds 已删除的业务记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    @BizTransactional
    public void onBusinessRemoved(FileBusinessType type, List<Long> businessIds) {
        if (ObjectUtils.isEmpty(businessIds) || type.removePolicy() != FileRemovePolicy.REMOVE) {
            return;
        }
        List<Long> ids = businessIds.stream().filter(Objects::nonNull).distinct().toList();
        for (List<Long> batch : Lists.partition(ids, fileProperties.getMaxDeleteBatchSize())) {
            removeByBusiness(type.module(), type.type(), batch);
        }
    }

    /**
     * 生成本次分享链接，功能权限由入口检查
     *
     * @param dto 文件 ID 和分享秒数
     * @return {@link FileShareLinkDTO} 链接及到期时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public FileShareLinkDTO share(SysFileShareDTO dto) {
        SysFile file = getAvailableFile(dto.fileId());
        FileShareLinkDTO link = fileObjectStorage.share(file, dto.durationSeconds(), uploadRules().maxShareSeconds());
        // 附件记到所属单据，文件 ID 和文件名写入附加数据，说明分享的是哪个文件
        operationLog.export(logBizId(file), file.getBusinessNo())
            .extra("fileId", String.valueOf(file.getId()))
            .extra("fileName", file.getOriginalName())
            .record("system.operation.file.share");
        return link;
    }

    /**
     * 打开原件，返回的流由 HTTP 入口或业务调用方关闭
     *
     * @param id          文件 ID
     * @param rangeHeader 可选单段字节范围
     * @return {@link FileContentDTO} 原件流及响应信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public FileContentDTO getContent(Long id, String rangeHeader) {
        return getContent(id, null, rangeHeader, false);
    }

    /**
     * 受限的内部读取：供消息附件、公告附件等已按自身业务完成授权的调用方读取文件元数据，不检查当前用户
     * 文件须存在、未删除，且属于调用方指定的工作区，不能借此读取其他工作区的文件
     *
     * @param id       文件 ID
     * @param tenantId 文件应属的工作区，平台为 null
     * @return {@link SysFile} 文件；不存在、已删除或不属于该工作区时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @DataScopeUnscoped
    public SysFile getInternalFile(Long id, Long tenantId) {
        if (id == null) {
            return null;
        }
        // 按文件应属的工作区查询，租户身份下也能读取平台公告的附件，查询范围仍限定在该工作区
        SysFile file = UserContextHolder.callInWorkspace(tenantId, () -> sysFileRepository.findById(id));
        if (file == null || FlagUtils.isTrue(file.getDeleted())
            || !Objects.equals(file.getTenantId(), tenantId)) {
            return null;
        }
        return file;
    }

    /**
     * 批量读取已由调用方完成业务授权的文件，排除已删除和其他工作区的文件；调用方按 ID 读取映射，缺失表示文件不可读取
     *
     * @param ids      文件 ID
     * @param tenantId 文件应属的工作区，平台为 null
     * @return {@link Map} 文件 ID 到当前仍可读取的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @DataScopeUnscoped
    public Map<Long, SysFile> getInternalFileMap(List<Long> ids, Long tenantId) {
        if (ObjectUtils.isEmpty(ids)) {
            return Map.of();
        }
        return UserContextHolder.callInWorkspace(tenantId, () -> sysFileRepository.findAllById(ids.stream().distinct().toList()))
            .stream()
            .filter(file -> !FlagUtils.isTrue(file.getDeleted())
                && Objects.equals(file.getTenantId(), tenantId))
            .collect(Collectors.toMap(SysFile::getId, Function.identity()));
    }

    /**
     * 打开已通过 {@link #getInternalFile(Long, Long)} 校验的文件原件，返回的流由调用方关闭
     *
     * @param file 文件
     * @return {@link FileContentDTO} 原件流及响应信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public FileContentDTO openInternal(SysFile file) {
        return fileObjectStorage.open(file, null);
    }

    /**
     * 读取图片缩略图，首次访问时生成
     *
     * @param id 文件 ID
     * @return {@code byte[]} JPEG 缩略图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public byte[] getThumbnail(Long id) {
        return fileObjectStorage.thumbnail(getAvailableFile(id), uploadRules().thumbnailEnabled());
    }

    /**
     * 批量读取缩略图；带单据 ID 时要求能读取该单据，不属于该单据、不可访问或无法生成缩略图的文件直接跳过
     *
     * @param owner 所属单据，可为空
     * @param ids   文件 ID
     * @return {@link List} 成功读取的缩略图，可能少于请求数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public List<SysFileThumbnailVO> getThumbnails(SysFileOwnerDTO owner, List<Long> ids) {
        UserContextHolder.require();
        fileAccessGuard.checkRead(owner);
        if (!uploadRules().thumbnailEnabled()) {
            return List.of();
        }

        // 1. 一次查出整批文件，只保留当前工作区内可访问的图片，带单据时还须属于该单据
        List<SysFile> files = callWithAccess(owner, () -> sysFileRepository.findAllById(ids.stream().distinct().toList()))
            .stream()
            .filter(SysFileService::isAvailable)
            .filter(file -> !FileAccessGuard.hasBusiness(owner)
                || file.isAttachedTo(owner.businessModule(), owner.businessType(), owner.businessId()))
            .filter(file -> FileType.IMAGE.getCode().equals(file.getFileType()))
            .toList();

        // 2. 逐个读取或生成，单个文件失败只影响自身，前端显示类型图标
        List<SysFileThumbnailVO> thumbnails = new ArrayList<>(files.size());
        for (SysFile file : files) {
            try {
                thumbnails.add(SysFileThumbnailVO.builder()
                    .id(file.getId())
                    .contentType(FileThumbnailGenerator.MIME_TYPE)
                    .content(fileObjectStorage.thumbnail(file, true))
                    .build());
            } catch (BizException ex) {
                log.debug("缩略图跳过, fileId={}", file.getId(), ex);
            }
        }
        return thumbnails;
    }

    /**
     * 按 ID 升序读取整批文件并逐项校验，全部通过后用一条 SQL 逻辑删除
     *
     * @param ids   文件 ID；重复 ID 会合并，不能为空或超过批量上限
     * @param check 读取后对每个文件执行的额外检查
     * @return {@link List} 已逻辑删除的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private List<SysFile> removeFiles(List<Long> ids, Consumer<SysFile> check) {
        assertBatch(ids);

        // 1. 按 ID 升序查询整批文件，更新时通过版本号防并发覆盖
        List<Long> sortedIds = ids.stream().distinct().sorted().toList();
        List<SysFile> files = DataScopeContextHolder.callWithWriteRules(
            () -> sysFileRepository.findActiveByIds(sortedIds));
        if (files.size() != sortedIds.size()) {
            throw BizException.i18n("common.row.not-accessible");
        }
        files.forEach(SysFileService::checkAvailable);

        // 2. 全部通过检查后一次写入，任一文件不符或版本冲突都使整批回滚
        files.forEach(check);
        markDeleted(files);
        return files;
    }

    /**
     * 写入当前操作人并逻辑删除整批文件
     *
     * @param files 待更新的文件列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private void markDeleted(List<SysFile> files) {
        UserContext user = UserContextHolder.require();
        files.forEach(file -> file.markDeleted(user));
        sysFileRepository.removeAll(files);
    }

    /**
     * 检查批量 ID：不能为空、不能含 null、不能超过批量上限
     *
     * @param ids 文件 ID 或业务记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private void assertBatch(List<Long> ids) {
        int limit = fileProperties.getMaxDeleteBatchSize();
        if (ObjectUtils.isEmpty(ids) || ids.size() > limit || ids.stream().anyMatch(Objects::isNull)) {
            throw BizException.i18n("file.selection.invalid", limit);
        }
    }

    /**
     * 读取当前工作区的有效文件；数据范围由查询拦截器处理，内部 API 调用时已豁免
     *
     * @param id 文件 ID
     * @return {@link SysFile} 有效文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private SysFile getAvailableFile(Long id) {
        UserContextHolder.require();
        var file = checkAvailable(sysFileRepository.findById(id));
        if (SystemFileTypes.TASK_RESULT.module().equals(file.getBusinessModule())
            && SystemFileTypes.TASK_RESULT.type().equals(file.getBusinessType())) {
            throw BizException.i18n("task.result.unavailable");
        }
        return file;
    }

    /**
     * 文件必须存在、未删除，且属于当前工作区
     *
     * @param file 查询结果，可为 null
     * @return {@link SysFile} 通过检查的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static SysFile checkAvailable(SysFile file) {
        if (!isAvailable(file)) {
            throw BizException.i18n("common.row.not-accessible");
        }
        return file;
    }

    /**
     * 文件是否存在、未删除，且属于当前工作区
     *
     * @param file 查询结果，可为 null
     * @return {@code boolean} 可访问时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static boolean isAvailable(SysFile file) {
        return file != null && !FlagUtils.isTrue(file.getDeleted())
            && Objects.equals(file.getTenantId(), UserContextHolder.tenantId());
    }

    /**
     * 去掉业务字段首尾空白并检查列长度
     *
     * @param value     字段值，可为空
     * @param maxLength 数据库列长度
     * @return {@link String} 处理后的值，空白时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static String normalizeBusinessField(String value, int maxLength) {
        String normalized = StringUtils.trimToNull(value);
        if (StringUtils.length(normalized) > maxLength) {
            throw BizException.i18n("file.business.invalid");
        }
        return normalized;
    }

    /**
     * 事务确定回滚时删除本次写入的原件，包括提交阶段失败的情况；结果未知时只记录日志
     *
     * @param object 本次写入的原件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private void registerRollbackCleanup(StoredFileObjectDTO object) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    fileObjectStorage.compensate(object);
                } else if (status == STATUS_UNKNOWN) {
                    log.error("文件登记事务结果未知, storageCode={}, objectKey={}", object.storageCode(),
                        object.objectKey());
                }
            }
        });
    }

    /**
     * 打开文件，返回的流必须由调用方关闭；显式下载时记录一次开始下载，预览和内部读取不记录
     * <p>
     * 带单据 ID 时要求能读取该单据并核对文件属于该单据，防止借单据权限读取其他文件
     *
     * @param id          文件 ID
     * @param owner       所属单据，可为空
     * @param rangeHeader 可选字节范围
     * @param download    是否为显式下载
     * @return {@link FileContentDTO} 已打开的文件流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public FileContentDTO getContent(Long id, SysFileOwnerDTO owner, String rangeHeader, boolean download) {
        fileAccessGuard.checkRead(owner);
        SysFile file = callWithAccess(owner, () -> getAvailableFile(id));
        fileAccessGuard.checkAttached(file, owner);
        return openForDownload(file, rangeHeader, download);
    }

    /**
     * 清理 afterId 之后的一批已逻辑删除文件的原件；单个文件失败不影响同批其他文件
     *
     * @param afterId 上一批最后一个 ID，从头开始时为 0
     * @return {@link FilePurgeBatchResult} 本批最后一个 ID、成功数和失败数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-30
     */
    public FilePurgeBatchResult purgeDeleted(long afterId) {
        List<SysFile> batch = sysFileRepository.findDeletedBatch(afterId, fileProperties.getCleanupBatchSize());
        List<Long> purgedIds = batch.stream().filter(fileObjectStorage::purge).map(SysFile::getId).toList();
        sysFileRepository.removePurged(purgedIds);
        long lastId = batch.isEmpty() ? afterId : batch.getLast().getId();
        return FilePurgeBatchResult.builder()
            .lastId(lastId)
            .removed(purgedIds.size())
            .failed(batch.size() - purgedIds.size())
            .build();
    }

    /**
     * 带单据 ID 时豁免文件本身的数据范围执行，调用前须已通过 {@link FileAccessGuard} 的单据检查；不带时照常按数据范围执行
     *
     * @param owner  所属单据，可为空
     * @param action 文件操作
     * @param <T>    结果类型
     * @return {@code T} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static <T> T callWithAccess(SysFileOwnerDTO owner, Supplier<T> action) {
        return FileAccessGuard.hasBusiness(owner) ? DataScopeContextHolder.callUnscoped(action) : action.get();
    }

    /**
     * 文件流打开成功后记录下载发起，不把它标记为浏览器下载完成
     *
     * @param file        已授权的文件
     * @param rangeHeader 可选字节范围
     * @param download    是否为显式下载
     * @return {@link FileContentDTO} 已打开的文件流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private FileContentDTO openForDownload(SysFile file, String rangeHeader, boolean download) {
        FileContentDTO content = fileObjectStorage.open(file, rangeHeader);
        // 断点续传和分段读取的后续请求不从首字节开始，只在首段记录，避免一次下载记多条
        if (download && content.offset() == 0) {
            operationLog.export(logBizId(file), file.getBusinessNo())
                .extra("fileId", String.valueOf(file.getId()))
                .extra("fileName", file.getOriginalName())
                .record("system.operation.file.download");
        }
        return content;
    }

    /**
     * 读取邮件和单据共用的默认 Logo，继承平台配置时从平台读取
     * 文件不存在或格式不受支持时返回空值
     *
     * @param setting  消息设置
     * @param tenantId 当前工作区的租户 ID，平台工作区为空
     * @return {@link SysFile} Logo 文件，没有或不可用时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public SysFile getMessageLogo(MessageSetting setting, Long tenantId) {
        Long fileId = setting.emailLogoFileId();
        if (fileId == null) {
            return null;
        }
        boolean inheritsPlatformLogo = tenantId != null
            && Objects.equals(fileId, sysSettingValueService.getMessageSetting(null).emailLogoFileId());
        Long logoTenantId = inheritsPlatformLogo ? null : tenantId;
        SysFile file = DataScopeContextHolder.callUnscoped(() -> getInternalFile(fileId, logoTenantId));
        if (file != null && !MessageSetting.isEmailLogoType(file.getMimeType())) {
            file = null;
        }
        if (file == null) {
            log.warn("邮件 Logo 文件不可用，邮件不显示 Logo, fileId={}", fileId);
        }
        return file;
    }

}
