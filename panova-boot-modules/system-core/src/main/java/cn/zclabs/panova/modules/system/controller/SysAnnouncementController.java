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
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.dto.VersionDTO;
import cn.zclabs.panova.infrastructure.web.FileResponseWriter;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.application.dto.announcement.*;
import cn.zclabs.panova.modules.system.application.service.SysAnnouncementService;
import cn.zclabs.panova.modules.system.application.service.SysUserService;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementOptionsVO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementSaveResultVO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementStatsVO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 公告管理：平台和租户在各自工作区管理公告，平台公告可以投放到租户
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */

@Validated
@RestController
@Tag(name = "公告管理")
@RequiredArgsConstructor
@RequestMapping("/sys/announcement")
public class SysAnnouncementController {

    /**
     * 阅读情况导出文件的类型
     */
    private static final String CSV_MIME = "text/csv;charset=UTF-8";

    private final SysAnnouncementService sysAnnouncementService;
    private final SysUserService sysUserService;

    /**
     * 分页查询当前工作区的公告
     *
     * @param queryDTO 分页和筛选条件
     * @return {@link R} 公告
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:announcement:page")
    @Operation(summary = "分页查询公告", description = "只查询当前工作区自己的公告，不含租户收到的平台公告")
    public R<RPage<SysAnnouncementVO>> page(@RequestBody SysAnnouncementQueryDTO queryDTO) {
        return R.ok(sysAnnouncementService.page(queryDTO));
    }

    /**
     * 公告编辑表单的下拉选项
     *
     * @return {@link R} 发布场景、接收人可选项和可投放的租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/options")
    @SaCheckPermission(value = {"sys:announcement:create", "sys:announcement:update"}, mode = SaMode.OR)
    @Operation(summary = "查询公告编辑选项", description = "返回发布场景、当前工作区的接收人可选项和可投放的租户；租户工作区的租户为空列表")
    public R<SysAnnouncementOptionsVO> options() {
        return R.ok(SysAnnouncementOptionsVO.builder()
            .publishScene(sysAnnouncementService.getPublishScene())
            .receivers(sysUserService.getContextOptions())
            .tenants(sysAnnouncementService.listTargetTenants())
            .build());
    }

    /**
     * 查询公告详情
     *
     * @param id 公告 ID
     * @return {@link R} 公告，含附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sys:announcement:detail")
    @Operation(summary = "查询公告详情", description = "包含正文、发布范围和附件")
    public R<SysAnnouncementVO> get(@Parameter(description = "公告 ID") @PathVariable Long id) {
        return R.ok(sysAnnouncementService.getById(id));
    }

    /**
     * 新建公告草稿
     *
     * @param saveDTO 公告内容
     * @return {@link R} 公告 ID 与版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping
    @SaCheckPermission("sys:announcement:create")
    @Operation(summary = "新建公告", description = "保存为草稿，发布须另行操作")
    public R<SysAnnouncementSaveResultVO> create(@Valid @RequestBody SysAnnouncementSaveDTO saveDTO) {
        return R.ok(sysAnnouncementService.create(saveDTO));
    }

    /**
     * 修改公告
     *
     * @param id      公告 ID
     * @param saveDTO 公告内容
     * @return {@link R} 公告 ID 与最新版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PutMapping("/{id}")
    @SaCheckPermission("sys:announcement:update")
    @Operation(summary = "修改公告", description = "草稿和预约可改全部字段；已发布只修正内容、附件、展示、置顶和过期时间")
    public R<SysAnnouncementSaveResultVO> update(@Parameter(description = "公告 ID") @PathVariable Long id,
                                                 @Valid @RequestBody SysAnnouncementSaveDTO saveDTO) {
        return R.ok(sysAnnouncementService.update(id, saveDTO));
    }

    /**
     * 删除草稿
     *
     * @param id  公告 ID
     * @param dto 乐观锁版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @DeleteMapping("/{id}")
    @SaCheckPermission("sys:announcement:delete")
    @Operation(summary = "删除公告", description = "只能删除草稿")
    public R<Void> remove(@Parameter(description = "公告 ID") @PathVariable Long id,
                          @Valid @RequestBody VersionDTO dto) {
        sysAnnouncementService.remove(id, dto.version());
        return R.ok();
    }

    /**
     * 发布草稿，有将来的定时发布时间时进入预约
     *
     * @param id  公告 ID
     * @param dto 乐观锁版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/{id}/publish")
    @SaCheckPermission("sys:announcement:publish")
    @Operation(summary = "发布公告", description = "定时发布时间在将来时进入预约，否则立即发布")
    public R<Void> publish(@Parameter(description = "公告 ID") @PathVariable Long id,
                           @Valid @RequestBody VersionDTO dto) {
        sysAnnouncementService.publish(id, dto.version());
        return R.ok();
    }

    /**
     * 取消预约，回到草稿
     *
     * @param id  公告 ID
     * @param dto 乐观锁版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/{id}/cancel-schedule")
    @SaCheckPermission("sys:announcement:publish")
    @Operation(summary = "取消预约", description = "预约中的公告回到草稿")
    public R<Void> cancelSchedule(@Parameter(description = "公告 ID") @PathVariable Long id,
                                  @Valid @RequestBody VersionDTO dto) {
        sysAnnouncementService.cancelSchedule(id, dto.version());
        return R.ok();
    }

    /**
     * 撤回已发布的公告
     *
     * @param id          公告 ID
     * @param withdrawDTO 撤回原因与版本号
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/{id}/withdraw")
    @SaCheckPermission("sys:announcement:withdraw")
    @Operation(summary = "撤回公告", description = "从个人列表移除；已发出的邮件和短信无法收回")
    public R<Void> withdraw(@Parameter(description = "公告 ID") @PathVariable Long id,
                            @Valid @RequestBody SysAnnouncementWithdrawDTO withdrawDTO) {
        sysAnnouncementService.withdraw(id, withdrawDTO.reason(), withdrawDTO.version());
        return R.ok();
    }

    /**
     * 把已过期或已撤回的公告复制为新草稿
     *
     * @param id  公告 ID
     * @param dto 源公告乐观锁版本号
     * @return {@link R} 新草稿 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/{id}/republish")
    @SaCheckPermission("sys:announcement:create")
    @Operation(summary = "再次发布", description = "复制为新草稿，编号、阅读和回执重新记录")
    public R<Long> republish(@Parameter(description = "公告 ID") @PathVariable Long id,
                             @Valid @RequestBody VersionDTO dto) {
        return R.ok(sysAnnouncementService.republish(id, dto.version()));
    }

    /**
     * 一次查询全体阅读汇总与筛选后的当前页人员
     *
     * @param id       公告 ID
     * @param queryDTO 人员筛选与分页条件
     * @return {@link R} 阅读情况
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/{id}/stats")
    @SaCheckPermission("sys:announcement:stats")
    @Operation(summary = "阅读情况", description = "统计当前仍可见的人员，已离开范围的人员作为历史记录列出")
    public R<SysAnnouncementStatsVO> stats(@Parameter(description = "公告 ID") @PathVariable Long id,
                                           @Valid SysAnnouncementReaderQueryDTO queryDTO) {
        return R.ok(sysAnnouncementService.getStats(id, queryDTO));
    }

    /**
     * 导出阅读情况
     *
     * @param id       公告 ID
     * @param response HTTP 响应
     * @throws IOException 写出失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/{id}/stats/export")
    @SaCheckPermission("sys:announcement:export")
    @Operation(summary = "导出阅读情况", description = "CSV 文件，UTF-8 带 BOM")
    public void exportStats(@Parameter(description = "公告 ID") @PathVariable Long id,
                            HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, FileContentDTO.ofBytes("announcement-%d-readers.csv".formatted(id),
            CSV_MIME, sysAnnouncementService.exportStats(id)), true);
    }

    /**
     * 提醒未读或未回执的人员
     *
     * @param id        公告 ID
     * @param remindDTO 渠道和提醒标识
     * @return {@link R} 本次提醒人数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping("/{id}/remind")
    @SaCheckPermission("sys:announcement:remind")
    @Operation(summary = "提醒未读", description = "同一提醒标识重复提交不会重复发送，两次提醒须间隔 10 分钟")
    public R<Integer> remind(@Parameter(description = "公告 ID") @PathVariable Long id,
                             @Valid @RequestBody SysAnnouncementRemindDTO remindDTO) {
        return R.ok(sysAnnouncementService.remind(id, remindDTO));
    }

    /**
     * 上传公告附件
     *
     * @param file 附件
     * @return {@link R} 登记后的文件
     * @throws IOException 读取上传内容失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @PostMapping(value = "/attachment", consumes = "multipart/form-data")
    @SaCheckPermission(value = {"sys:announcement:create", "sys:announcement:update"}, mode = SaMode.OR)
    @Operation(summary = "上传公告附件", description = "保存公告后才成为附件")
    public R<SysFileVO> uploadAttachment(@RequestPart("file") MultipartFile file) throws IOException {
        try (InputStream stream = file.getInputStream()) {
            return R.ok(sysAnnouncementService.createAttachment(file.getOriginalFilename(), stream));
        }
    }

    /**
     * 读取公告附件
     *
     * @param id       公告 ID
     * @param fileId   文件 ID
     * @param download 是否下载
     * @param response HTTP 响应
     * @throws IOException 读取或写出失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @GetMapping("/{id}/attachment/{fileId}")
    @SaCheckPermission("sys:announcement:detail")
    @Operation(summary = "读取公告附件", description = "文件须在该公告的附件清单中")
    public void attachment(@Parameter(description = "公告 ID") @PathVariable Long id,
                           @Parameter(description = "文件 ID") @PathVariable Long fileId,
                           @RequestParam(defaultValue = "false") boolean download,
                           HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysAnnouncementService.getAttachmentContent(id, fileId), download);
    }
}
