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

package cn.zclabs.panova.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.dto.VersionDTO;
import cn.zclabs.panova.infrastructure.web.FileResponseWriter;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.application.dto.file.*;
import cn.zclabs.panova.modules.system.application.service.SysFileTemplateService;
import cn.zclabs.panova.modules.system.controller.vo.file.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * 单据模板控制器，平台工作区维护平台模板，租户工作区维护本租户模板；工作区由会话决定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-13
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "单据模板")
@RequestMapping("/sys/file-template")
public class SysFileTemplateController {

    private final SysFileTemplateService sysFileTemplateService;

    /**
     * 模板维护页的记录：本工作区的记录，租户工作区另加可继承的平台记录
     *
     * @param query 业务和模板类型筛选
     * @return {@link R} 模板记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @GetMapping
    @SaCheckPermission("sys:file-template:list")
    @Operation(summary = "查询单据模板", description = "返回本工作区的记录，租户工作区另返回可继承的平台记录，包括已停用的，可按业务和模板类型筛选")
    public R<List<SysFileTemplateVO>> listTemplates(@Valid @ModelAttribute SysFileTemplateQueryDTO query) {
        return R.ok(sysFileTemplateService.listTemplates(query));
    }

    /**
     * 已注册导出器的业务及可用于筛选的时间字段
     *
     * @return {@link R} 可导出业务列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @GetMapping("/export-business")
    @SaCheckPermission("sys:file-template:list")
    @Operation(summary = "可建导出模板的业务", description = "列出已注册导出器的业务及可用于筛选的时间字段")
    public R<List<SysExportBusinessVO>> listExportBusinesses() {
        return R.ok(sysFileTemplateService.listExportBusinesses());
    }

    /**
     * 某个业务的导出字段与可选时间维度
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型，单据模板或数据模板
     * @return {@link R} 字段、自定义字段、可选时间字段和示例数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @GetMapping("/export-fields")
    @SaCheckPermission("sys:file-template:list")
    @Operation(summary = "导出字段", description = "供模板编辑页插入字段、选择时间字段和查看示例数据")
    public R<SysExportFieldsVO> getExportFields(@RequestParam String businessModule,
                                                @RequestParam String businessType,
                                                @RequestParam(required = false) FileTemplateType templateType) {
        return R.ok(sysFileTemplateService.getExportFields(businessModule, businessType, templateType));
    }

    /**
     * 某个业务声明的导入用途清单，导入模板维护页选择用途与格式规则时使用
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link R} 导入用途编码、名称、范围与支持格式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @GetMapping("/import-purposes")
    @SaCheckPermission("sys:file-template:list")
    @Operation(summary = "导入用途清单", description = "返回业务声明的导入用途、范围、支持格式与文件数限制")
    public R<List<SysImportPurposeVO>> listImportPurposes(@RequestParam String businessModule,
                                                          @RequestParam String businessType) {
        return R.ok(sysFileTemplateService.listImportPurposes(businessModule, businessType));
    }

    /**
     * 识别上传的数据模板文件，返回表头、数据占位符列及公式锁定状态
     *
     * @param file           数据模板文件，兼容 XLSX 与 CSV
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link R} 识别结果
     * @throws IOException 读取上传文件失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @PostMapping(value = "/dataset/inspect", consumes = "multipart/form-data")
    @SaCheckPermission(value = {"sys:file-template:create", "sys:file-template:update"}, mode = SaMode.OR)
    @Operation(summary = "识别数据模板文件", description = "识别 XLSX 或 CSV 的表头和占位符，并检查 XLSX 中的公式及其引用列")
    public R<SysDatasetInspectVO> inspectDataset(@RequestPart("file") MultipartFile file,
                                                 @RequestParam String businessModule,
                                                 @RequestParam String businessType) throws IOException {
        return R.ok(sysFileTemplateService.inspectDataset(
            businessModule, businessType, file.getOriginalFilename(), file.getBytes()));
    }

    /**
     * 业务页面可选的模板
     *
     * @param query 业务、模板类型，导入另按范围筛选，导出另按记录方式筛选
     * @return {@link R} 当前工作区生效且启用的模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @GetMapping("/available")
    @Operation(summary = "可用模板", description = "导入导出弹框使用，须持有该业务登记的导入或导出权限")
    public R<List<SysAvailableTemplateVO>> listAvailable(@Valid @ModelAttribute SysFileTemplateAvailableQueryDTO query) {
        return R.ok(sysFileTemplateService.listAvailable(query));
    }

    /**
     * 下载业务页面可选的导入模板
     *
     * @param id             导入模板 ID
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param response       HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @GetMapping("/available/{id}/content")
    @Operation(summary = "下载可用的导入模板", description = "须持有该业务登记的导入权限，平台模板也可下载")
    public void availableContent(@PathVariable Long id, @RequestParam String businessModule,
                                 @RequestParam String businessType, HttpServletResponse response) throws IOException {
        SysFileTemplateAvailableQueryDTO query = SysFileTemplateAvailableQueryDTO.builder()
            .businessModule(businessModule)
            .businessType(businessType)
            .templateType(FileTemplateType.IMPORT)
            .build();
        FileResponseWriter.writeAndClose(response, sysFileTemplateService.getAvailableContent(id, query), true);
    }

    /**
     * 上传模板文件，保存模板时再绑定
     *
     * @param file 上传的文件
     * @return {@link R} 登记后的文件
     * @throws IOException 上传文件读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    @SaCheckPermission(value = {"sys:file-template:create", "sys:file-template:update"}, mode = SaMode.OR)
    @Operation(summary = "上传模板文件", description = "文件暂不关联业务，新建或修改模板时传入返回的文件 ID")
    public R<SysFileVO> uploadFile(@RequestPart("file") MultipartFile file) throws IOException {
        try (InputStream stream = file.getInputStream()) {
            return R.ok(sysFileTemplateService.uploadFile(file.getOriginalFilename(), stream));
        }
    }

    /**
     * 新建一条模板记录
     *
     * @param dto 新建请求
     * @return {@link R} 模板 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @PostMapping
    @SaCheckPermission("sys:file-template:create")
    @Operation(summary = "新建单据模板", description = "导出模板同一编码下逐个添加格式，保存时用示例数据检查占位符")
    public R<Long> createTemplate(@Valid @RequestBody SysFileTemplateCreateDTO dto) {
        return R.ok(sysFileTemplateService.create(dto));
    }

    /**
     * 修改一条模板记录，文件 ID 变化时替换文件
     *
     * @param id  模板 ID
     * @param dto 修改请求
     * @return {@link R} 无返回数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @PutMapping("/{id}")
    @SaCheckPermission("sys:file-template:update")
    @Operation(summary = "修改单据模板", description = "业务、模板类型、编码和格式不能修改；替换文件后旧文件逻辑删除")
    public R<Void> updateTemplate(@PathVariable Long id, @Valid @RequestBody SysFileTemplateUpdateDTO dto) {
        sysFileTemplateService.update(id, dto);
        return R.ok();
    }

    /**
     * 删除一条模板记录及其文件
     *
     * @param id  模板 ID
     * @param dto 乐观锁版本号
     * @return {@link R} 无返回数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @DeleteMapping("/{id}")
    @SaCheckPermission("sys:file-template:delete")
    @Operation(summary = "删除单据模板", description = "仍被同编码 PDF 用作源格式的记录不能删除")
    public R<Void> removeTemplate(@PathVariable Long id, @Valid @RequestBody VersionDTO dto) {
        sysFileTemplateService.remove(id, dto.version());
        return R.ok();
    }

    /**
     * 以继承的整组记录为基础另存到本工作区
     *
     * @param dto 业务、模板类型、编码及模板组标识及页面加载时的平台模板列表（含各条 ID 与版本号）
     * @return {@link R} 无返回数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @PostMapping("/group/override")
    @SaCheckPermission("sys:file-template:create")
    @Operation(summary = "覆盖模板", description = "租户以平台同编码的整组记录为基础另存一份")
    public R<Void> overrideGroup(@Valid @RequestBody SysFileTemplateGroupOverrideDTO dto) {
        sysFileTemplateService.override(dto);
        return R.ok();
    }

    /**
     * 恢复继承，删除本工作区这个编码的整组记录
     *
     * @param dto 业务、模板类型、编码及模板组标识及本租户当前模板列表（含各条 ID 与版本号）
     * @return {@link R} 无返回数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @PostMapping("/group/restore")
    @SaCheckPermission("sys:file-template:delete")
    @Operation(summary = "恢复继承", description = "租户删除本工作区这个编码的整组记录，回到平台的一组")
    public R<Void> restoreGroup(@Valid @RequestBody SysFileTemplateGroupRestoreDTO dto) {
        sysFileTemplateService.restore(dto);
        return R.ok();
    }

    /**
     * 下载本工作区模板的文件
     *
     * @param id       模板 ID
     * @param response HTTP 响应
     * @throws IOException 文件读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @GetMapping("/content/{id}")
    @SaCheckPermission("sys:file-template:list")
    @Operation(summary = "下载模板文件", description = "只能下载当前工作区的模板文件")
    public void templateContent(@PathVariable Long id, HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysFileTemplateService.getContent(id), true);
    }


    /**
     * 用示例数据预览编辑中的导出模板记录
     *
     * @param dto      编辑中的内容，编辑中预览时传 id
     * @param response HTTP 响应
     * @throws IOException 响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @PostMapping("/preview")
    @SaCheckPermission(value = {"sys:file-template:create", "sys:file-template:update"}, mode = SaMode.OR)
    @Operation(summary = "预览导出模板", description = "用示例数据填充编辑中的内容，不保存，也不改变生效版本")
    public void preview(@Valid @RequestBody SysFileTemplateCreateDTO dto, HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysFileTemplateService.preview(dto), true);
    }
}
