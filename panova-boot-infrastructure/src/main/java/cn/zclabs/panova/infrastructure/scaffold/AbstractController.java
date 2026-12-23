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

package cn.zclabs.panova.infrastructure.scaffold;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 提供分页、详情、创建、更新和批量删除入口，每次调用先检查对应动作权限
 * <p>
 * 子类通过 service 方法提供应用服务，权限前缀在初始化时从 RequestMapping 的首个路径推导
 * 该基类检查操作权限，行范围、租户隔离和业务约束由后续组件及服务负责
 *
 * @param <VO> 返回 VO
 * @param <Q>  分页查询 DTO
 * @param <C>  创建 DTO
 * @param <U>  更新 DTO
 * @param <S>  应用服务类型，需继承 AbstractService
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
public abstract class AbstractController<VO, Q, C, U, S extends AbstractService<?, VO, Q, C, U, ?>> {

    /**
     * Bean 初始化时确定的 CRUD 权限码前缀，不在每次请求中重新计算
     */
    private String permissionPrefix;

    /**
     * 暴露 Service 给基类使用，并供子类业务方法直接调用
     *
     * @return {@code S} 应用服务实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    protected abstract S service();

    /**
     * 初始化权限前缀，优先使用 RequestMapping 的首个 value，否则使用首个 path
     * 去掉路径两端的斜杠，将内部斜杠替换为冒号，不合并多个映射路径
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @PostConstruct
    private void initPermissionPrefix() {
        RequestMapping mapping = this.getClass().getAnnotation(RequestMapping.class);
        if (mapping == null) {
            throw new IllegalStateException("缺少 @RequestMapping 注解：%s".formatted(getClass().getName()));
        }
        String path = mapping.value().length > 0 ? mapping.value()[0] : mapping.path()[0];
        this.permissionPrefix = path.replaceAll("^/|/$", Chars.EMPTY).replace(Chars.SLASH, Chars.COLON);
    }

    /**
     * 分页查询
     *
     * @param queryDTO 分页查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @PostMapping("/page")
    @Operation(summary = "分页查询", description = "按提交的查询条件分页返回当前资源")
    public R<RPage<VO>> page(@RequestBody Q queryDTO) {
        StpUtil.checkPermission(permissionOf(CrudPermissionAction.PAGE));
        return R.ok(service().page(queryDTO));
    }

    /**
     * 查询详情
     *
     * @param id 主键 ID
     * @return {@link R} 详情返回对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @GetMapping("/{id}")
    @Operation(summary = "查询详情", description = "按唯一标识查询当前资源的详细信息")
    public R<VO> getById(@PathVariable Long id) {
        StpUtil.checkPermission(permissionOf(CrudPermissionAction.DETAIL));
        return R.ok(service().getById(id));
    }

    /**
     * 检查创建权限并调用应用服务，默认返回主键，子类可重写为其他创建结果
     *
     * @param createDTO 创建请求对象
     * @return {@link R} 保存后的主键 ID，子类可重写并返回更多创建结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @PostMapping
    @Operation(summary = "新增", description = "根据提交的信息创建当前资源")
    public R<?> create(@Valid @RequestBody C createDTO) {
        StpUtil.checkPermission(permissionOf(CrudPermissionAction.CREATE));
        return R.ok(service().create(createDTO));
    }

    /**
     * 更新
     *
     * @param updateDTO 更新请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @PutMapping
    @Operation(summary = "更新", description = "根据提交的信息更新当前资源")
    public R<Void> update(@Valid @RequestBody U updateDTO) {
        StpUtil.checkPermission(permissionOf(CrudPermissionAction.UPDATE));
        service().update(updateDTO);
        return R.ok();
    }

    /**
     * 批量删除
     *
     * @param ids 主键 ID 列表
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @DeleteMapping
    @Operation(summary = "批量删除", description = "按唯一标识列表批量删除当前资源")
    public R<Void> remove(@RequestBody List<Long> ids) {
        StpUtil.checkPermission(permissionOf(CrudPermissionAction.DELETE));
        service().remove(ids);
        return R.ok();
    }

    /**
     * 按通用 CRUD 动作定义拼接权限码
     *
     * @param action CRUD 动作
     * @return {@link String} 完整权限码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private String permissionOf(CrudPermissionAction action) {
        return "%s%s%s".formatted(permissionPrefix, Chars.COLON, action.getPermissionSuffix());
    }
}
