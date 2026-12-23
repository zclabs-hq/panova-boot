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

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.dto.VersionDTO;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimit;
import cn.zclabs.panova.infrastructure.scaffold.AbstractController;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.tablefilter.FilterableTable;
import cn.zclabs.panova.infrastructure.web.FileResponseWriter;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.dto.SysEnableStatusUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.identity.*;
import cn.zclabs.panova.modules.system.application.dto.user.*;
import cn.zclabs.panova.modules.system.application.service.*;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysVerifyCodeSendVO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysIdentityStatusVO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysIdentityValueVO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysStepUpVO;
import cn.zclabs.panova.modules.system.controller.vo.oauth.SysOAuthAuthorizeVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysUserPreferenceSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.user.*;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.constants.SystemTableKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * 系统用户管理控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "系统用户管理")
@RequestMapping("/sys/user")
public class SysUserController
    extends AbstractController<SysUserVO, SysUserQueryDTO, SysUserCreateDTO, SysUserUpdateDTO, SysUserService> {

    private final SysIdentityBindingService sysIdentityBindingService;
    private final SysTenantInvitationService sysTenantInvitationService;
    private final SysTenantUserService sysTenantUserService;
    private final SysUserPreferenceService sysUserPreferenceService;
    private final SysUserService sysUserService;

    @Override
    protected SysUserService service() {
        return sysUserService;
    }

    /**
     * 分页查询当前租户用户
     *
     * @param queryDTO 查询条件
     * @return {@link R} 当前租户用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @PostMapping("/page")
    @SaCheckPermission("sys:user:page")
    @FilterableTable(tableKey = SystemTableKeys.WORKSPACE_USER, workspace = WorkspaceType.TENANT)
    @Operation(summary = "分页查询用户", description = "分页返回当前租户的成员，包含已停用的成员，状态按成员关系返回")
    public R<RPage<SysUserVO>> page(@Validated @RequestBody SysUserQueryDTO queryDTO) {
        return R.ok(sysUserService.page(queryDTO));
    }

    /**
     * 查询用户详情：租户工作区只能查看本租户成员
     *
     * @param id 用户 ID
     * @return {@link R} 用户详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @GetMapping("/{id}")
    @SaCheckPermission("sys:user:detail")
    @Operation(summary = "查询用户详情", description = "租户工作区只能查看本租户成员的资料")
    public R<SysUserVO> getById(@PathVariable Long id) {
        return R.ok(sysUserService.getWorkspaceUserById(id));
    }

    /**
     * 新增用户：平台工作区创建普通账号；租户工作区创建账号并加入本租户，账号已存在时返回可加入提示，不带该账号资料
     *
     * @param createDTO 用户创建请求
     * @return {@link R} 新用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @PostMapping
    @SaCheckPermission("sys:user:create")
    @Operation(summary = "新增用户", description = "平台工作区创建不带平台角色的普通账号，需要平台角色时使用平台用户接口；"
        + "租户工作区创建账号并加入当前租户，账号已存在时返回可加入提示，受操作人与租户限流约束，超限时返回 HTTP 429")
    public R<Long> create(@Valid @RequestBody SysUserCreateDTO createDTO) {
        if (WorkspaceContextGuard.current() == WorkspaceType.TENANT) {
            return R.ok(sysTenantUserService.createMember(createDTO));
        }
        return R.ok(sysUserService.create(createDTO));
    }

    /**
     * 提交加入当前租户的邀请请求，被邀请人接受后才建立成员关系
     *
     * @param joinDTO 邀请请求，携带登录账号
     * @return {@link R} 请求提交结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PostMapping("/join")
    @SaCheckPermission(SysTenantInvitationService.INVITE_PERMISSION)
    @Operation(summary = "邀请已有账号",
        description = "提交后仅向符合条件的账号发出邀请。两个发起入口共用限额，超限时返回 HTTP 429。")
    public R<Void> join(@Valid @RequestBody SysUserJoinDTO joinDTO) {
        sysTenantInvitationService.inviteByIdentifier(IdentityType.ACCOUNT, joinDTO.getAccount());
        return R.ok();
    }

    /**
     * 批量删除用户：平台工作区删除账号，租户工作区只把成员移出本租户
     *
     * @param ids 用户 ID 列表
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @DeleteMapping
    @SaCheckPermission("sys:user:delete")
    @Operation(summary = "删除用户", description = "平台工作区删除账号；租户工作区只移出本租户成员关系，不删除账号")
    public R<Void> remove(@RequestBody List<Long> ids) {
        if (WorkspaceContextGuard.current() == WorkspaceType.TENANT) {
            sysTenantUserService.removeCurrentMembers(ids);
        } else {
            sysUserService.remove(ids);
        }
        return R.ok();
    }

    /**
     * 获取当前登录用户上下文
     *
     * @return {@link R} 当前登录用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/me/context")
    @SaCheckLogin
    @ApiLog(ApiLogMode.NO_BODY)
    @Operation(summary = "查询我的工作上下文", description = "返回当前登录身份对应的用户资料、角色权限、导航菜单、组织岗位、运行时系统设置与界面偏好")
    public R<SysUserContextVO> getCurrentContext() {
        return R.ok(sysUserService.getCurrentContext());
    }

    /**
     * 获取指定用户上下文
     *
     * @param id 用户 ID
     * @return {@link R} 指定用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/{id}/context")
    @SaCheckPermission("sys:user:context:detail")
    @Operation(summary = "查询用户工作上下文", description = "返回指定用户的资料、角色权限、导航菜单及组织岗位信息")
    public R<SysUserContextVO> getContextById(@PathVariable Long id) {
        return R.ok(sysUserService.getContextById(id));
    }

    /**
     * 更新指定用户上下文配置
     *
     * @param id        用户 ID
     * @param updateDTO 用户上下文配置更新请求对象
     * @return {@link R} 更新后的成员或账号版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PutMapping("/{id}/context")
    @SaCheckPermission("sys:user:context:update")
    @Operation(summary = "配置用户组织上下文", description = "校验成员或账号版本后统一保存指定用户所属的组织、部门及岗位关系")
    public R<Integer> updateContext(@PathVariable Long id, @Valid @RequestBody SysUserContextUpdateDTO updateDTO) {
        return R.ok(sysUserService.updateContext(id, updateDTO));
    }

    /**
     * 获取用户配置选项
     *
     * @return {@link R} 用户配置选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @GetMapping("/context/options")
    @SaCheckPermission("sys:user:context:options")
    @Operation(summary = "查询用户配置选项", description = "返回可分配的组织、部门、岗位及角色，供用户上下文配置使用")
    public R<SysUserContextVO.Options> getContextOptions() {
        return R.ok(sysUserService.getContextOptions());
    }

    /**
     * 更新当前登录用户资料
     *
     * @param updateDTO 当前用户资料更新请求对象
     * @return {@link R} 更新后的用户资料
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @PutMapping("/me/profile")
    @SaCheckPermission("sys:user:me:profile")
    @Operation(summary = "更新我的个人资料", description = "更新当前登录用户的昵称、姓名和性别；邮箱和手机号在账号安全中验证后修改")
    public R<SysUserVO> updateCurrentProfile(@Valid @RequestBody SysUserProfileUpdateDTO updateDTO) {
        return R.ok(sysUserService.updateCurrentProfile(updateDTO));
    }

    /**
     * 修改当前登录用户密码
     *
     * @param updateDTO 密码修改请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @PutMapping("/me/password")
    @RateLimit(key = "'user:me:password:' + #currentUserId", max = 5, window = 10)
    @SaCheckPermission("sys:user:me:password")
    @Operation(summary = "修改我的登录密码", description = "校验原密码后设置新密码，并结束当前账号已有的登录会话")
    public R<Void> updatePassword(@Valid @RequestBody SysUserPasswordUpdateDTO updateDTO) {
        sysUserService.updatePassword(updateDTO);
        return R.ok();
    }

    /**
     * 查询当前登录用户各登录方式的状态
     *
     * @return {@link R} 账号、邮箱、手机号的状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @GetMapping("/me/identities")
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "查询我的登录方式", description = "返回账号、邮箱和手机号的验证状态与掩码后的地址；只有已验证的邮箱和手机号能用于登录")
    public R<List<SysIdentityStatusVO>> listCurrentIdentities() {
        return R.ok(sysIdentityBindingService.listCurrentStatuses());
    }

    /**
     * 查看当前登录用户自己的完整邮箱或手机号
     *
     * @param identityType 邮箱或手机号
     * @return {@link R} 完整地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @GetMapping("/me/identities/{identityType}/value")
    @RateLimit(key = "'user:me:identity-value:' + #currentUserId", max = 30)
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "查看我的完整邮箱或手机号", description = "返回当前用户自己的完整地址，已验证时取登录身份，未验证时取联系方式")
    public R<SysIdentityValueVO> getCurrentIdentityValue(@PathVariable IdentityType identityType) {
        return R.ok(sysIdentityBindingService.getCurrentValue(identityType));
    }

    /**
     * 向当前登录用户已验证的邮箱或手机号发送身份验证码
     *
     * @param sendDTO 接收方式
     * @return {@link R} 发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @PostMapping("/me/step-up/code")
    @RateLimit(key = "'user:me:step-up-code:' + #currentUserId", max = 5, window = 10)
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "发送身份验证码", description = "向当前用户已验证的邮箱或手机号发送验证码，用于验证身份")
    public R<SysVerifyCodeSendVO> sendStepUpCode(@Valid @RequestBody SysStepUpCodeSendDTO sendDTO) {
        return R.ok(sysIdentityBindingService.sendStepUpCode(sendDTO.getIdentityType()));
    }

    /**
     * 验证当前登录用户的身份
     *
     * @param stepUpDTO 验证身份请求
     * @return {@link R} 身份验证令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @PostMapping("/me/step-up")
    @RateLimit(key = "'user:me:step-up:' + #currentUserId", max = 5, window = 10)
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "验证身份", description = "用当前密码或已验证的邮箱、手机号验证码验证身份，返回绑定当前登录会话的身份验证令牌，10 分钟内有效")
    public R<SysStepUpVO> stepUp(@Valid @RequestBody SysIdentityStepUpDTO stepUpDTO) {
        return R.ok(sysIdentityBindingService.stepUp(stepUpDTO));
    }

    /**
     * 向待绑定的新邮箱或手机号发送验证码
     *
     * @param identityType 邮箱或手机号
     * @param sendDTO      身份验证令牌和新地址
     * @return {@link R} 发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @PostMapping("/me/identities/{identityType}/code")
    @RateLimit(key = "'user:me:identity-code:' + #currentUserId", max = 10, window = 10)
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "发送绑定验证码", description = "验证身份后，向待绑定的新邮箱或手机号发送验证码；已被其他账号绑定的地址不能绑定")
    public R<SysVerifyCodeSendVO> sendIdentityCode(@PathVariable IdentityType identityType,
                                                   @Valid @RequestBody SysIdentityCodeSendDTO sendDTO) {
        return R.ok(sysIdentityBindingService.sendBindCode(identityType, sendDTO));
    }

    /**
     * 绑定或换绑当前登录用户的邮箱或手机号
     *
     * @param identityType 邮箱或手机号
     * @param bindDTO      身份验证令牌、新地址和验证码
     * @return {@link R} 绑定后的状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @PutMapping("/me/identities/{identityType}")
    @RateLimit(key = "'user:me:identity-bind:' + #currentUserId", max = 10, window = 10)
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "绑定或换绑邮箱、手机号", description = "校验新地址收到的验证码后完成绑定或换绑，联系方式同步为该地址；换绑时通知原地址")
    public R<SysIdentityStatusVO> bindIdentity(@PathVariable IdentityType identityType,
                                               @Valid @RequestBody SysIdentityBindDTO bindDTO) {
        return R.ok(sysIdentityBindingService.bind(identityType, bindDTO));
    }

    /**
     * 获取绑定扫码平台账号的扫码参数
     *
     * @param identityType 扫码平台身份类型
     * @param authorizeDTO 身份验证令牌
     * @return {@link R} 授权页地址和一次性 state
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @PostMapping("/me/identities/{identityType}/authorize")
    @RateLimit(key = "'user:me:identity-authorize:' + #currentUserId", max = 10, window = 10)
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "获取扫码绑定参数", description = "验证身份后签发只对当前登录会话有效的 state，返回平台授权页地址")
    public R<SysOAuthAuthorizeVO> authorizeOAuthIdentity(@PathVariable IdentityType identityType,
                                                         @Valid @RequestBody SysIdentityOAuthAuthorizeDTO authorizeDTO) {
        return R.ok(sysIdentityBindingService.authorizeOAuth(identityType, authorizeDTO));
    }

    /**
     * 绑定或换绑当前登录用户的扫码平台账号
     *
     * @param identityType 扫码平台身份类型
     * @param bindDTO      授权码和 state
     * @return {@link R} 绑定后的状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @PutMapping("/me/identities/{identityType}/oauth")
    @RateLimit(key = "'user:me:identity-bind:' + #currentUserId", max = 10, window = 10)
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "绑定或换绑扫码平台账号", description = "核对 state 后用授权码换取平台账号并完成绑定；平台账号已绑定其他用户时拒绝")
    public R<SysIdentityStatusVO> bindOAuthIdentity(@PathVariable IdentityType identityType,
                                                    @Valid @RequestBody SysIdentityOAuthBindDTO bindDTO) {
        return R.ok(sysIdentityBindingService.bindOAuth(identityType, bindDTO));
    }

    /**
     * 解绑当前登录用户的邮箱、手机号或扫码平台账号
     *
     * @param identityType 邮箱、手机号或扫码平台
     * @param unbindDTO    身份验证令牌
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @DeleteMapping("/me/identities/{identityType}")
    @SaCheckPermission("sys:user:me:identity")
    @Operation(summary = "解绑登录方式", description = "验证身份后解绑，之后不能再用该方式登录；邮箱、手机号同时清空联系方式并通知原地址")
    public R<Void> unbindIdentity(@PathVariable IdentityType identityType,
                                  @Valid @RequestBody SysIdentityUnbindDTO unbindDTO) {
        sysIdentityBindingService.unbind(identityType, unbindDTO);
        return R.ok();
    }

    /**
     * 查询当前用户可以保存的时区
     *
     * @return {@link R} 时区选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @GetMapping("/me/time-zones")
    @SaCheckPermission("sys:user:me:time-zone:options")
    @Operation(summary = "查询可选时区", description = "返回当前用户可以保存的时区、名称和当前偏移")
    public R<List<SysUserTimeZoneOptionVO>> listCurrentTimeZones() {
        return R.ok(sysUserPreferenceService.listTimeZoneOptions());
    }

    /**
     * 保存当前登录用户提交的界面偏好变更
     *
     * @param updateDTO 偏好变更请求对象
     * @return {@link R} 合并后的生效偏好
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @PutMapping("/me/preferences")
    @SaCheckPermission("sys:user:me:preferences")
    @Operation(summary = "保存我的界面偏好", description = "按字段合并保存当前用户显式修改的界面偏好，返回合并后的生效值")
    public R<SysUserPreferenceSettingVO> updateCurrentPreferences(@Valid @RequestBody SysUserPreferenceUpdateDTO updateDTO) {
        return R.ok(sysUserPreferenceService.updateCurrentPreference(updateDTO));
    }

    /**
     * 清空当前登录用户的个人偏好，恢复继承租户/平台默认
     *
     * @return {@link R} 恢复继承后的生效偏好
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @DeleteMapping("/me/preferences")
    @SaCheckPermission("sys:user:me:preferences")
    @Operation(summary = "重置我的界面偏好", description = "清空当前用户的个人偏好覆盖，恢复继承租户或平台默认值")
    public R<SysUserPreferenceSettingVO> removeCurrentPreferences() {
        return R.ok(sysUserPreferenceService.removeCurrentPreference());
    }

    /**
     * 读取当前登录用户的手写签名
     *
     * @return {@link R} 当前签名，没有签名时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @GetMapping("/me/signature")
    @SaCheckPermission("sys:user:me:signature")
    @Operation(summary = "查询我的签名", description = "返回当前签名的文件 ID 和更新时间，没有签名时返回空")
    public R<SysUserSignatureVO> getCurrentSignature() {
        return R.ok(sysUserService.getCurrentSignature());
    }

    /**
     * 读取当前登录用户的签名图片
     *
     * @param response HTTP 响应
     * @throws IOException 图片读取或响应写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @GetMapping("/me/signature/image")
    @SaCheckPermission("sys:user:me:signature")
    @Operation(summary = "读取我的签名图片", description = "返回当前签名的 PNG 图片，没有签名时提示先签写")
    public void getCurrentSignatureImage(HttpServletResponse response) throws IOException {
        FileResponseWriter.writeAndClose(response, sysUserService.getCurrentSignatureContent(), false);
    }

    /**
     * 保存当前登录用户新写的签名，旧签名文件保留，已办理的审批记录仍显示原签名
     *
     * @param file    签名图片
     * @param version 预期账号乐观锁版本
     * @return {@link R} 新的签名
     * @throws IOException 读取上传内容失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @PostMapping(value = "/me/signature", consumes = "multipart/form-data")
    @SaCheckPermission("sys:user:me:signature")
    @Operation(summary = "保存我的签名", description = "校验账号版本后保存 PNG 图片，大小不超过 512KB")
    public R<SysUserSignatureVO> updateCurrentSignature(
        @RequestPart("file") MultipartFile file,
        @RequestParam("version") @NotNull(message = "{common.validation.version.required}")
        @Min(value = 0, message = "{common.validation.version.required}") Integer version) throws IOException {
        if (file.isEmpty() || file.getSize() > SystemFileTypes.SIGNATURE_MAX_BYTES) {
            throw BizException.i18n("system.user.signature.too-large", SystemFileTypes.SIGNATURE_MAX_KB);
        }
        if (!SystemFileTypes.SIGNATURE_MIME_TYPE.equalsIgnoreCase(file.getContentType())) {
            throw BizException.i18n("system.user.signature.type");
        }
        return R.ok(sysUserService.updateCurrentSignature(file.getBytes(), version));
    }

    /**
     * 删除当前登录用户的签名，签名文件保留供已办理的审批记录引用
     *
     * @param dto 预期账号乐观锁版本
     * @return {@link R} 清空后的签名状态与账号版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @DeleteMapping("/me/signature")
    @SaCheckPermission("sys:user:me:signature")
    @Operation(summary = "删除我的签名", description = "校验账号版本后只清空当前签名，已办理的审批记录仍显示原签名")
    public R<SysUserSignatureVO> removeCurrentSignature(@Valid @RequestBody VersionDTO dto) {
        return R.ok(sysUserService.removeCurrentSignature(dto.version()));
    }

    /**
     * 设置当前登录用户的主组织
     *
     * @param orgId 目标组织 ID
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PutMapping("/me/org/primary/{orgId}")
    @SaCheckPermission("sys:user:me:org:primary")
    @Operation(summary = "设置我的主组织", description = "将当前用户已加入的指定组织设置为主组织")
    public R<Void> updateCurrentPrimaryOrg(@PathVariable Long orgId) {
        sysUserService.updateCurrentPrimaryOrg(orgId);
        return R.ok();
    }

    /**
     * 设置当前登录用户在指定部门的主岗位
     *
     * @param positionId 目标岗位 ID
     * @param deptId     部门 ID，主岗位唯一性按 (userId, deptId) 维度
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PutMapping("/me/position/primary/{positionId}/{deptId}")
    @SaCheckPermission("sys:user:me:position:primary")
    @Operation(summary = "设置我的主岗位", description = "将当前用户在指定部门已关联的岗位设置为该部门主岗位")
    public R<Void> updateCurrentPrimaryPosition(@PathVariable Long positionId, @PathVariable Long deptId) {
        sysUserService.updateCurrentPrimaryPosition(positionId, deptId);
        return R.ok();
    }

    /**
     * 管理员重置指定用户密码
     *
     * @param id       用户 ID
     * @param resetDTO 重置请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @PutMapping("/{id}/password/reset")
    @SaCheckPermission("sys:user:password:reset")
    @Operation(summary = "重置用户登录密码", description = "为指定用户设置新密码，并结束该用户已有的登录会话")
    public R<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody SysUserPasswordResetDTO resetDTO) {
        sysUserService.resetPassword(id, resetDTO.getNewPassword());
        return R.ok();
    }

    /**
     * 查询指定用户的登录锁定状态
     *
     * @param id 用户 ID
     * @return {@link R} 账号、邮箱、手机号各自的连续失败次数和剩余锁定时长
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @GetMapping("/{id}/login-locks")
    @SaCheckPermission("sys:user:login:unlock")
    @Operation(summary = "查询用户登录锁定", description = "只在平台后台使用；返回账号和已验证的邮箱、手机号各自的连续失败次数与剩余锁定秒数")
    public R<List<SysUserLoginLockVO>> listLoginLocks(@PathVariable Long id) {
        return R.ok(sysUserService.listLoginLocks(id));
    }

    /**
     * 解除指定用户的登录锁定
     *
     * @param id 用户 ID
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @DeleteMapping("/{id}/login-locks")
    @SaCheckPermission("sys:user:login:unlock")
    @Operation(summary = "解除用户登录锁定", description = "只在平台后台使用；清除账号、邮箱、手机号的锁定和连续失败次数，操作写入操作日志")
    public R<Void> unlockLogin(@PathVariable Long id) {
        sysUserService.unlockLogin(id);
        return R.ok();
    }

    /**
     * 查询指定用户各登录方式的状态
     *
     * @param id 用户 ID
     * @return {@link R} 账号、邮箱、手机号的状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @GetMapping("/{id}/identities")
    @SaCheckPermission("sys:user:detail")
    @Operation(summary = "查询用户登录方式", description = "返回指定用户账号、邮箱、手机号和扫码平台账号的验证状态与掩码后的地址；管理员录入的联系方式在用户验证前显示为未验证")
    public R<List<SysIdentityStatusVO>> listIdentities(@PathVariable Long id) {
        return R.ok(sysIdentityBindingService.listUserStatuses(id));
    }

    /**
     * 解除指定用户已验证的邮箱、手机号或扫码平台账号
     *
     * @param id           用户 ID
     * @param identityType 邮箱、手机号或扫码平台
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @DeleteMapping("/{id}/identities/{identityType}")
    @SaCheckPermission("sys:user:identity:unbind")
    @Operation(summary = "解除用户登录方式", description = "处理员工换号或离职：解除已验证的邮箱、手机号或扫码平台账号，联系方式保留为未验证，操作写入操作日志")
    public R<Void> removeIdentity(@PathVariable Long id, @PathVariable IdentityType identityType) {
        sysUserService.removeIdentity(id, identityType);
        return R.ok();
    }

    /**
     * 切换用户启用 / 禁用状态
     *
     * @param id        用户 ID
     * @param updateDTO 状态更新请求对象
     * @return {@link R} 操作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @PatchMapping("/{id}/status")
    @SaCheckPermission("sys:user:status")
    @Operation(summary = "更新用户状态", description = "平台工作区启停账号；租户工作区只启停本租户成员关系，禁用后该用户在本租户的登录会话立即失效")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody SysEnableStatusUpdateDTO updateDTO) {
        if (WorkspaceContextGuard.current() == WorkspaceType.TENANT) {
            sysTenantUserService.updateCurrentMemberStatus(id, updateDTO.getStatus());
        } else {
            sysUserService.updateStatus(id, updateDTO.getStatus());
        }
        return R.ok();
    }
}
