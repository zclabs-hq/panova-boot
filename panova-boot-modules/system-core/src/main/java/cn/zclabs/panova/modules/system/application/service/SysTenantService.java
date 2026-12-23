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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.api.enums.TenantStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantAssembler;
import cn.zclabs.panova.modules.system.application.assembler.TenantQuotasJson;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantQuotaUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantAggregateVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUsageVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.TenantQuotas;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageRegistry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.util.*;

/**
 * 管理租户基本信息与状态，完整创建流程由 {@link SysTenantCreationService} 负责
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Service
@RequiredArgsConstructor
public class SysTenantService
    extends AbstractService<SysTenant, SysTenantVO, SysTenantQueryDTO, SysTenantCreateDTO, SysTenantUpdateDTO, SysTenantRepository> {

    private final SysTenantAssembler sysTenantAssembler;

    private final SysImpersonationSessionService sysImpersonationSessionService;
    private final SysLoginSessionService sysLoginSessionService;
    private final SysTenantPlanService sysTenantPlanService;
    private final SysTenantQuotaService sysTenantQuotaService;
    private final SysUserService sysUserService;

    private final OperationLogRecorder operationLog;

    private final SysTenantRepository sysTenantRepository;

    private final SysCodeRuleApi sysCodeRuleApi;

    private final FileStorageRegistry fileStorageRegistry;

    @Override
    protected SysTenantRepository repository() {
        return sysTenantRepository;
    }

    @Override
    protected SysTenantAssembler assembler() {
        return sysTenantAssembler;
    }

    @Override
    public SysTenantVO getById(Long id) {
        if (UserContextHolder.session().isTenant() && !Objects.equals(id, UserContextHolder.tenantId())) {
            throw BizException.i18n("common.row.not-accessible");
        }
        SysTenant tenant = getTenantOrThrow(id);
        SysTenantVO detail = Optional.ofNullable(super.getById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant.invalid"));
        detail.setUsage(sysTenantQuotaService.listUsage(tenant));
        return detail;
    }

    /**
     * 查询租户详情，包括基本信息、活跃成员数和管理员摘要
     *
     * @param id 租户ID
     * @return {@link SysTenantAggregateVO} 租户详情
     * @throws BizException 租户不存在时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public SysTenantAggregateVO getAggregateById(Long id) {
        WorkspaceContextGuard.assertPlatform();
        // 1. 查询租户基本信息，找不到时直接报错
        SysTenantVO tenant = Optional.ofNullable(getById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant.not-found"));

        // 2. 复用用量中的启用成员数，并组装所有者作为租户管理员摘要
        long memberCount = tenant.getUsage().stream()
            .filter(usage -> TenantQuotaType.MEMBER_COUNT.getCode().equals(usage.code()))
            .mapToLong(SysTenantUsageVO::used).findFirst().orElse(0);
        SysTenantAggregateVO.Admin admin = buildAdminSummary(tenant.getOwnerUserId());

        return SysTenantAggregateVO.builder().tenant(tenant).memberCount(memberCount).admin(admin).build();
    }

    /**
     * 按所有者用户 ID 组装租户管理员摘要，未指定所有者或用户已删除时返回 {@code null}
     *
     * @param ownerUserId 租户所有者用户ID
     * @return {@link SysTenantAggregateVO.Admin} 管理员摘要；缺失时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private SysTenantAggregateVO.Admin buildAdminSummary(Long ownerUserId) {
        return Optional.ofNullable(ownerUserId)
            .map(sysUserService::getById)
            .map(sysTenantAssembler::toAdminSummary)
            .orElse(null);
    }

    /**
     * 确认租户已启用且未过到期日及宽限期，登录、选择租户和切换租户时都会调用
     *
     * @param id 租户ID
     * @return {@link SysTenant} 可进入的租户实体
     * @throws BizException 租户不存在、非启用态或已到期时抛出（用户可恢复提示）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public SysTenant getActiveTenantOrThrow(Long id) {
        SysTenant tenant = Optional.ofNullable(sysTenantRepository.findById(id))
            .orElseThrow(() -> BizException.i18n("system.tenant.not-found.select"));
        tenant.assertEnterable();
        return tenant;
    }

    /**
     * 按 ID 查询租户，启用和到期状态由调用方判断
     *
     * @param id 租户ID
     * @return {@link SysTenant} 租户实体
     * @throws BizException 租户不存在时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public SysTenant getTenantOrThrow(Long id) {
        return Optional.ofNullable(sysTenantRepository.findById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant.invalid"));
    }

    /**
     * 按 ID 升序查询租户实体，不校验启用、归档或到期状态
     *
     * @param ids 租户ID集合
     * @return {@link List} 租户实体列表（按租户ID升序）；入参为空返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public List<SysTenant> listByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return List.of();
        }
        return sysTenantRepository.findByIds(ids).stream()
            .sorted(Comparator.comparing(SysTenant::getId))
            .toList();
    }

    /**
     * 仅保存租户基本信息，完整创建流程须调用 {@code SysTenantCreationService.createWithInitialization}
     *
     * @param createDTO 创建请求对象
     * @return {@link Long} 主键 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @BizTransactional
    public Long create(SysTenantCreateDTO createDTO) {
        WorkspaceContextGuard.assertPlatform();
        sysTenantPlanService.getAssignable(createDTO.getPlanId());
        assertNameUnique(createDTO.getName(), null);
        assertFullNameUnique(createDTO.getFullName(), null);
        SysTenant tenant = toCreateEntity(createDTO);
        tenant.setQuotaOverrides(TenantQuotas.empty());
        tenant.setFileStorageCode(checkedFileStorageCode(createDTO.getFileStorageCode()));

        // 新租户启用时须仍在到期日及宽限期允许的期限内
        if (tenant.isExpired()) {
            throw BizException.i18n("system.tenant.expire-date.past");
        }

        String code = StringUtils.isBlank(createDTO.getCode())
            ? sysCodeRuleApi.next(CodeRules.SYSTEM_TENANT) : createDTO.getCode();
        assertCodeUnique(code, null);
        tenant.setCode(code);

        // 新建租户默认为启用状态，创建请求不接受状态字段，后续通过专用接口变更
        tenant.setStatus(TenantStatus.ACTIVE.getCode());
        sysTenantRepository.save(tenant);
        return tenant.getId();
    }

    /**
     * 更新租户基本信息，不允许直接修改 {@code code}、{@code ownerUserId} 和 {@code status}
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void update(SysTenantUpdateDTO updateDTO) {
        WorkspaceContextGuard.assertPlatform();
        // 1. 读取租户并拒绝修改已归档的租户
        SysTenant existing = Optional.ofNullable(sysTenantRepository.findById(updateDTO.getId()))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant.not-found"));
        if (TenantStatus.ARCHIVED.matches(existing.getStatus())) {
            throw BizException.i18n("system.tenant.archived.update-forbidden");
        }

        // 2. 检查到期日、名称和存储配置，仅当到期日本次被改到今天之前才拒绝
        // 允许对已过期租户在不改动到期日的前提下继续编辑其他信息
        boolean expiryMovedToPast = Optional.ofNullable(updateDTO.getExpiredDate())
            .filter(date -> date.isBefore(LocalDate.now(SysTenant.EXPIRATION_ZONE)))
            .filter(date -> !date.equals(existing.getExpiredDate()))
            .isPresent();
        if (expiryMovedToPast) {
            throw BizException.i18n("system.tenant.expire-date.past");
        }

        if (!Objects.equals(existing.getPlanId(), updateDTO.getPlanId())) {
            sysTenantPlanService.getAssignable(updateDTO.getPlanId());
        }
        assertNameUnique(updateDTO.getName(), updateDTO.getId());
        assertFullNameUnique(updateDTO.getFullName(), updateDTO.getId());
        SysTenant tenant = toUpdateEntity(updateDTO);
        tenant.setFileStorageCode(checkedFileStorageCode(updateDTO.getFileStorageCode()));

        // 3. 保留编码、所有者、状态和单独配额，按版本更新后记录本次修改
        tenant.setQuotaOverrides(existing.getQuotaOverrides());
        tenant.setCode(existing.getCode());
        tenant.setOwnerUserId(existing.getOwnerUserId());
        tenant.setStatus(existing.getStatus());
        VersionChecks.assertUpdated(sysTenantRepository.update(tenant));
        operationLog.update(updateDTO.getId(), existing.getCode())
            .record("system.operation.tenant.update");
    }

    /**
     * 切换租户生命周期状态：归档不可逆，必须校验租户版本；启停可按来源状态条件更新或带版本更新
     *
     * @param id              租户ID
     * @param status          目标状态：0-禁用 1-启用 2-归档
     * @param expectedVersion 预期乐观锁版本；归档必填，启停可选
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @BizTransactional
    public void updateStatus(Long id, Integer status, Integer expectedVersion) {
        // 1. 仅平台后台可变更租户状态，归档必须校验版本号
        WorkspaceContextGuard.assertPlatform();
        Optional.ofNullable(TenantStatus.of(status))
            .orElseThrow(() -> BizException.i18n(ResultCode.BAD_REQUEST, "common.status.invalid"));
        boolean archiving = TenantStatus.ARCHIVED.matches(status);
        if (archiving) {
            VersionChecks.requireVersion(expectedVersion);
        }

        SysTenant existing = Optional.ofNullable(sysTenantRepository.findById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant.not-found"));
        if (TenantStatus.ARCHIVED.matches(existing.getStatus())) {
            throw BizException.i18n("system.tenant.archived.status-forbidden");
        }

        // 2. 归档或携带版本时核对版本并条件更新；未带版本的启停按来源状态条件更新，同态跳过
        int updated;
        if (expectedVersion != null) {
            VersionChecks.assertMatches(existing.getVersion(), expectedVersion);
            updated = sysTenantRepository.updateStatus(id, status, expectedVersion);
        } else {
            if (Objects.equals(existing.getStatus(), status)) {
                return;
            }
            updated = sysTenantRepository.updateStatusIfSource(id, existing.getStatus(), status);
        }
        if (updated == 0) {
            throw BizException.i18n(ResultCode.CONCURRENT_UPDATE, "system.tenant.status.concurrent-update");
        }

        // 3. 停用或归档提交后再撤销普通登录和代入会话，避免因状态更新回滚而误下线
        if (TenantStatus.DISABLED.matches(status) || archiving) {
            revokeTenantSessionsAfterCommit(id);
        }
        if (!Objects.equals(existing.getStatus(), status)) {
            operationLog.update(id, existing.getCode())
                .record("system.operation.tenant.status");
        }
    }

    /**
     * 登记租户状态提交后的会话清理，当前没有实际事务或未开启事务同步时直接执行
     *
     * @param tenantId 目标租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void revokeTenantSessionsAfterCommit(Long tenantId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()
            || !TransactionSynchronizationManager.isActualTransactionActive()) {
            revokeTenantSessions(tenantId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                revokeTenantSessions(tenantId);
            }
        });
    }

    /**
     * 租户停用或归档后，依次撤销该租户的普通登录会话并终止进行中的代入会话
     *
     * @param tenantId 目标租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void revokeTenantSessions(Long tenantId) {
        sysLoginSessionService.revokeActiveByTenantId(tenantId, LoginSessionRevokeReason.TENANT_DISABLED);
        sysImpersonationSessionService.terminateAllByTargetTenant(tenantId);
    }

    /**
     * 在平台后台批量删除已归档的租户，归档流程负责发起会话撤销
     *
     * @param ids 租户主键集合
     * @throws BizException 集合中存在未归档租户时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @BizTransactional
    public void remove(Collection<Long> ids) {
        WorkspaceContextGuard.assertPlatform();
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        // 一次查出待删租户再校验归档状态，避免按 ID 逐条查库
        List<SysTenant> removedTenants = sysTenantRepository.findByIds(ids);
        boolean hasUnarchived = removedTenants.stream().anyMatch(tenant -> !tenant.isArchived());
        if (hasUnarchived) {
            throw BizException.i18n("system.tenant.delete.not-archived");
        }
        sysTenantRepository.removeByIds(ids);
        removedTenants.forEach(tenant -> operationLog.delete(tenant.getId(), tenant.getCode())
            .record("system.operation.tenant.remove"));
    }

    /**
     * 查询已过到期日及宽限期的启用租户，由巡检任务逐个调用 {@link #disableExpiredTenant} 独立停用
     *
     * @return {@link List} 已到期的启用租户列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public List<SysTenant> listExpiredActiveTenants() {
        return sysTenantRepository.findExpiredActive(LocalDate.now(SysTenant.EXPIRATION_ZONE));
    }

    /**
     * 到期巡检停用单个租户，更新时再次检查启用状态和到期情况，提交后撤销普通登录和代入会话
     * 扫描到停用之间若被续期或手动改状态，条件更新 0 行则跳过，避免误停用
     *
     * @param tenantId 租户ID
     * @return {@code boolean} 是否实际停用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @BizTransactional
    public boolean disableExpiredTenant(Long tenantId) {
        if (sysTenantRepository.disableIfExpired(tenantId, LocalDate.now(SysTenant.EXPIRATION_ZONE)) == 0) {
            return false;
        }
        revokeTenantSessionsAfterCommit(tenantId);
        operationLog.update(tenantId, null)
            .record("system.operation.tenant.expired");
        return true;
    }

    /**
     * 校验租户指定的存储可接收新上传；为空表示使用平台默认存储
     *
     * @param fileStorageCode 存储标识，可为空
     * @return {@link String} 去除空白后的存储标识，未指定时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private String checkedFileStorageCode(String fileStorageCode) {
        String code = StringUtils.trimToNull(fileStorageCode);
        if (code != null) {
            fileStorageRegistry.getUploadable(code);
        }
        return code;
    }

    /**
     * 校验租户编码全局唯一
     *
     * @param code      待校验编码
     * @param excludeId 更新场景排除自身ID；创建场景传 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void assertCodeUnique(String code, Long excludeId) {
        if (StringUtils.isBlank(code)) {
            return;
        }
        if (sysTenantRepository.existsByCode(code, excludeId)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.tenant.code.already-exists", code);
        }
    }

    /**
     * 校验租户名称（简称）全局唯一
     *
     * @param name      待校验名称（简称）
     * @param excludeId 更新场景排除自身ID；创建场景传 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void assertNameUnique(String name, Long excludeId) {
        if (StringUtils.isBlank(name)) {
            return;
        }
        if (sysTenantRepository.existsByName(name, excludeId)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.tenant.name.already-exists", name);
        }
    }

    /**
     * 校验租户全称全局唯一
     *
     * @param fullName  待校验全称
     * @param excludeId 更新场景排除自身ID；创建场景传 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public void assertFullNameUnique(String fullName, Long excludeId) {
        if (StringUtils.isBlank(fullName)) {
            return;
        }
        if (sysTenantRepository.existsByFullName(fullName, excludeId)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.tenant.full-name.already-exists", fullName);
        }
    }

    /**
     * 独立调整配额，保留租户资料和套餐，按版本更新识别并发修改
     *
     * @param id  租户 ID
     * @param dto 单独配额与版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void updateQuotas(Long id, SysTenantQuotaUpdateDTO dto) {
        WorkspaceContextGuard.assertPlatform();
        SysTenant tenant = Optional.ofNullable(sysTenantRepository.findById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant.not-found"));
        if (tenant.isArchived()) {
            throw BizException.i18n("system.tenant.archived.update-forbidden");
        }
        tenant.setVersion(VersionChecks.assertMatches(tenant.getVersion(), dto.version()));
        tenant.setQuotaOverrides(TenantQuotasJson.parseRequest(dto.quotaOverrides()));
        VersionChecks.assertUpdated(sysTenantRepository.update(tenant));
        operationLog.update(id, tenant.getCode()).record("system.operation.tenant.quota");
    }
}
