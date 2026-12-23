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
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.system.application.dto.recyclebin.SysRecycleBinQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysRecycleBinService;
import cn.zclabs.panova.modules.system.controller.vo.recyclebin.SysRecycleBinTypeVO;
import cn.zclabs.panova.modules.system.controller.vo.recyclebin.SysRecycleBinVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 通用回收站管理：平台后台与租户工作区分别管理各自工作区的已删除记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Validated
@RestController
@Tag(name = "通用回收站")
@RequiredArgsConstructor
@RequestMapping("/sys/recycle-bin")
public class SysRecycleBinController {

    private final SysRecycleBinService sysRecycleBinService;

    /**
     * 分页查询当前工作区的回收站记录
     *
     * @param queryDTO 筛选与分页参数
     * @return {@link R} 回收站分页列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @PostMapping("/page")
    @SaCheckPermission("sys:recycle-bin:page")
    @Operation(summary = "分页查询回收站", description = "平台后台仅查询平台级记录，租户工作区仅查询本租户记录")
    public R<RPage<SysRecycleBinVO>> page(@RequestBody SysRecycleBinQueryDTO queryDTO) {
        return R.ok(sysRecycleBinService.page(queryDTO));
    }

    /**
     * 查询当前工作区已注册的回收站业务类型选项
     *
     * @return {@link R} 业务类型选项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @GetMapping("/types")
    @SaCheckPermission("sys:recycle-bin:page")
    @Operation(summary = "查询回收站业务类型", description = "返回当前工作区已装配且支持的回收站业务类型选项")
    public R<List<SysRecycleBinTypeVO>> types() {
        return R.ok(sysRecycleBinService.listTypes());
    }

    /**
     * 恢复一条可恢复状态的回收站记录
     *
     * @param id 回收站记录 ID
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @PostMapping("/{id}/restore")
    @SaCheckPermission("sys:recycle-bin:restore")
    @Operation(summary = "恢复回收站记录", description = "复核恢复条件并还原原业务表逻辑删除标记，同步记录操作日志与变更审计")
    public R<Void> restore(@Parameter(description = "回收站记录 ID") @PathVariable Long id) {
        sysRecycleBinService.restore(id);
        return R.ok();
    }

    /**
     * 彻底删除一条回收站记录及其底层业务数据
     *
     * @param id 回收站记录 ID
     * @return {@link R} 空结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @DeleteMapping("/{id}/purge")
    @SaCheckPermission("sys:recycle-bin:purge")
    @Operation(summary = "彻底删除回收站记录", description = "物理删除原业务表记录并清理关联业务资源，操作不可撤销")
    public R<Void> purge(@Parameter(description = "回收站记录 ID") @PathVariable Long id) {
        sysRecycleBinService.purge(id);
        return R.ok();
    }
}
