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

package cn.zclabs.panova.modules.sales.application.service;

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.DateTimeUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionWriteGuard;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.sales.api.enums.SalesBillType;
import cn.zclabs.panova.modules.sales.api.enums.SalesOrderStatus;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderApprovalSubmitDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderUpdateDTO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderApprovalPreparationVO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderDashboardSummaryVO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.modules.sales.domain.entity.SalesOrder;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDailyTrend;
import cn.zclabs.panova.modules.sales.domain.model.SalesOrderDashboardMetrics;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.sales.infrastructure.recyclebin.SalesOrderRecycleBinHandler;
import cn.zclabs.panova.modules.system.api.approval.ApprovalDocumentHandler;
import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.customfield.SysCustomFieldApi;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi;
import cn.zclabs.panova.modules.system.api.recyclebin.SysRecycleBinApi;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRecordCommandDTO;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.util.ReflectionUtils;

import java.beans.PropertyDescriptor;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 销售订单应用服务
 * <p>
 * 编辑、删除和提交审批在 WRITE 范围内校验单据状态与版本号，通过带版本条件的更新保证并发安全
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
@Service
@RequiredArgsConstructor
public class SalesOrderService
    extends AbstractService<SalesOrder, SalesOrderVO, SalesOrderQueryDTO, SalesOrderCreateDTO, SalesOrderUpdateDTO, SalesOrderRepository>
    implements ApprovalDocumentHandler {

    /**
     * 工作台订单趋势统计天数
     */
    private static final int DASHBOARD_TREND_DAYS = 7;

    /**
     * 订单导入必填受控字段列表，提交导入任务前须确认均处于可编辑状态
     */
    private static final List<String> IMPORT_REQUIRED_CONTROLLED_FIELDS = List.of("billType", "amount");

    private final SalesOrderRepository salesOrderRepository;

    private final SalesOrderAssembler salesOrderAssembler;

    private final ObjectProvider<SysApprovalApi> flowApprovalApiProvider;
    private final SysCodeRuleApi sysCodeRuleApi;
    private final SysCustomFieldApi sysCustomFieldApi;
    private final SysFileApi sysFileApi;
    private final SysOrgAffiliationApi sysOrgAffiliationApi;
    private final SysRecycleBinApi sysRecycleBinApi;

    private final FieldPermissionWriteGuard fieldPermissionWriteGuard;
    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;

    private final OperationLogRecorder operationLog;

    @Override
    protected SalesOrderRepository repository() {
        return salesOrderRepository;
    }

    @Override
    protected SalesOrderAssembler assembler() {
        return salesOrderAssembler;
    }

    /**
     * 分页查询销售订单；若单据类型对当前查看人设为 {@link FieldPermissionLevel#HIDDEN}，自动忽略单据类型筛选条件以防止旁路枚举值推断
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 销售订单分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Override
    public RPage<SalesOrderVO> page(SalesOrderQueryDTO queryDTO) {
        SalesOrderQueryDTO effectiveQuery = queryDTO;
        if (queryDTO != null && StringUtils.isNotBlank(queryDTO.getBillType())
            && fieldPermissionAuthorizer.getLevel(SalesDataResources.ORDER, "billType") == FieldPermissionLevel.HIDDEN) {
            effectiveQuery = copyWithoutBillType(queryDTO);
        }
        return super.page(effectiveQuery);
    }

    /**
     * 创建销售订单，校验字段可写性、组织与部门归属及自定义字段后分配单据号
     *
     * @param createDTO 创建请求
     * @return {@link Long} 新订单 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @Override
    @BizTransactional
    public Long create(SalesOrderCreateDTO createDTO) {
        fieldPermissionWriteGuard.assertCreatable(SalesDataResources.ORDER, createDTO);

        SalesBillType.requireValid(createDTO.getBillType());
        sysOrgAffiliationApi.assertDeptInOrg(createDTO.getOrgId(), createDTO.getDeptId());
        Map<String, Object> extFields = sysCustomFieldApi.validateForCreate(SalesDataResources.ORDER, createDTO.getExtFields());

        SalesOrder order = prepareOrder(createDTO);
        order.setBillNo(sysCodeRuleApi.next(CodeRules.SALES_ORDER, Map.of(CodeVariables.BILL_TYPE, createDTO.getBillType())));
        order.setExtFields(extFields);
        salesOrderRepository.save(order);
        recordCreation(order);

        return order.getId();
    }

    /**
     * 校验当前身份是否允许提交销售订单导入（要求导入必填受控字段均处于可编辑状态）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public void assertImportable() {
        fieldPermissionAuthorizer.inBatch(() -> {
            fieldPermissionWriteGuard.assertFieldsEditable(SalesDataResources.ORDER, IMPORT_REQUIRED_CONTROLLED_FIELDS);
            sysCustomFieldApi.assertImportable(SalesDataResources.ORDER);
            return null;
        });
    }

    /**
     * 在一个事务内写入已校验的一批订单并逐单登记日志
     *
     * @param commands 当前批次的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @BizTransactional
    public void createBatch(List<SalesOrderCreateDTO> commands) {
        if (ObjectUtils.isEmpty(commands)) {
            return;
        }
        // 1. 读取文件期间授权可能变化，写入前按当前身份重新校验整批数据
        List<Map<String, Object>> fields = fieldPermissionAuthorizer.inBatch(() -> {
            assertImportable();
            fieldPermissionWriteGuard.assertCreatableBatch(SalesDataResources.ORDER, commands);
            Set<OrgDeptPair> affiliations = new LinkedHashSet<>();
            List<Map<String, Object>> submitted = new ArrayList<>(commands.size());
            for (SalesOrderCreateDTO command : commands) {
                SalesBillType.requireValid(command.getBillType());
                if (command.getOrgId() != null || command.getDeptId() != null) {
                    affiliations.add(new OrgDeptPair(command.getOrgId(), command.getDeptId()));
                }
                submitted.add(command.getExtFields());
            }
            affiliations.forEach(pair -> sysOrgAffiliationApi.assertDeptInOrg(pair.orgId(), pair.deptId()));
            return sysCustomFieldApi.validateBatchForCreate(SalesDataResources.ORDER, submitted);
        });

        // 2. 整批通过校验后再分配单号
        List<String> billNos = sysCodeRuleApi.nextBatch(CodeRules.SALES_ORDER, commands.stream()
            .map(command -> Map.of(CodeVariables.BILL_TYPE, command.getBillType())).toList());
        List<SalesOrder> orders = new ArrayList<>(commands.size());
        for (int i = 0; i < commands.size(); i++) {
            SalesOrder order = prepareOrder(commands.get(i));
            order.setBillNo(billNos.get(i));
            order.setExtFields(fields.get(i));
            orders.add(order);
        }

        // 3. 批量保存后已取得订单 ID，逐单写入创建日志
        salesOrderRepository.saveAll(orders);
        orders.forEach(this::recordCreation);
    }

    /**
     * 构建待保存的草稿
     *
     * @param dto 新增请求
     * @return {@link SalesOrder} 待写入的草稿
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private SalesOrder prepareOrder(SalesOrderCreateDTO dto) {
        SalesOrder order = toCreateEntity(dto);
        order.setStatus(SalesOrderStatus.DRAFT);
        order.setApprovalSubmitted(false);
        return order;
    }

    /**
     * 给新增订单登记操作日志
     *
     * @param order 已写入并取得 ID 的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private void recordCreation(SalesOrder order) {
        operationLog.create(order.getId(), order.getBillNo()).record("sales.operation.order.create");
    }

    /**
     * 更新销售订单，校验乐观锁版本、状态与字段权限后按条件原子更新，单据号不变
     *
     * @param updateDTO 更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @Override
    @BizTransactional
    public void update(SalesOrderUpdateDTO updateDTO) {
        // 1. 查询 WRITE 范围内的订单，确认处于可编辑状态且版本未变
        SalesOrder order = requireEditable(DataScopeContextHolder.callWithWriteRules(
            () -> salesOrderRepository.findById(updateDTO.getId())));
        int expectedVersion = VersionChecks.assertMatches(order.getVersion(), updateDTO.getVersion());
        fieldPermissionWriteGuard.assertEditable(SalesDataResources.ORDER, order, updateDTO);
        if (updateDTO.getBillType() != null) {
            SalesBillType.requireValid(updateDTO.getBillType());
        }
        sysOrgAffiliationApi.assertDeptInOrg(updateDTO.getOrgId(), updateDTO.getDeptId());

        // 2. 拒绝整块 extFields: null；非空补丁在原值副本上按键合并，空对象或缺键不改写 ext_fields 列
        if (updateDTO.isExtFieldsSpecified() && updateDTO.getExtFields() == null) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "sales.order.ext-fields.null-not-allowed");
        }
        SalesOrder patch = toUpdateEntity(updateDTO);
        if (ObjectUtils.isNotEmpty(updateDTO.getExtFields())) {
            patch.setExtFields(sysCustomFieldApi.mergeForUpdate(
                SalesDataResources.ORDER, order.getExtFields(), updateDTO.getExtFields()));
        } else {
            patch.setExtFields(null);
        }
        boolean updated = DataScopeContextHolder.callWithWriteRules(
            () -> salesOrderRepository.updateEditable(patch, expectedVersion));
        VersionChecks.assertUpdated(updated);

        // 单据号创建后不变，直接沿用前面查到的值（READ 与 WRITE 权限独立，可写不代表可读）
        operationLog.update(updateDTO.getId(), order.getBillNo())
            .record("sales.operation.order.update");
    }

    /**
     * 禁止跳过版本校验执行无版本批量删除，调用方须改用 {@link #removeWithVersions(List)}
     *
     * @param ids 订单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Override
    @BizTransactional
    public void remove(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        throw BizException.i18n(ResultCode.BAD_REQUEST, "common.version.required");
    }

    /**
     * 按打开快照的 ID 与版本批量逻辑删除订单；拒绝重复 ID，任一订单越权、状态不符或版本过期时整批回滚
     *
     * @param items 待删除订单的 ID 与乐观锁版本列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @BizTransactional
    public void removeWithVersions(List<IdVersionDTO> items) {
        if (ObjectUtils.isEmpty(items)) {
            return;
        }

        // 1. 拒绝重复 ID，按 ID 升序排列保证稳定写顺序
        Set<Long> seenIds = new HashSet<>();
        for (IdVersionDTO item : items) {
            if (!seenIds.add(item.id())) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "common.id.duplicate");
            }
        }
        List<IdVersionDTO> sortedItems = items.stream()
            .sorted(Comparator.comparing(IdVersionDTO::id))
            .toList();
        List<Long> sortedIds = sortedItems.stream().map(IdVersionDTO::id).toList();

        // 2. 查询 WRITE 范围内的全部待删订单，校验存在性、状态和版本号
        List<SalesOrder> orders = DataScopeContextHolder.callWithWriteRules(
            () -> salesOrderRepository.findByIds(sortedIds));
        if (orders.size() != sortedIds.size()) {
            throw BizException.i18n("common.row.not-accessible");
        }
        Map<Long, SalesOrder> ordersById = orders.stream()
            .collect(Collectors.toMap(SalesOrder::getId, Function.identity()));
        List<SalesOrder> orderedOrders = new ArrayList<>(sortedItems.size());
        for (IdVersionDTO item : sortedItems) {
            SalesOrder order = requireEditable(ordersById.get(item.id()));
            VersionChecks.assertMatches(order.getVersion(), item.version());
            orderedOrders.add(order);
        }

        // 3. 提前确认待撤回单据所需的审批能力可用，避免无审批实现时先写删库再回滚
        List<SalesOrder> submitted = orderedOrders.stream()
            .filter(order -> !Boolean.FALSE.equals(order.getApprovalSubmitted())).toList();
        SysApprovalApi approval = null;
        if (!submitted.isEmpty()) {
            approval = flowApprovalApiProvider.getIfAvailable();
            if (approval == null) {
                throw BizException.i18n("sales.order.approval.cancel-unavailable");
            }
        }

        // 4. 按 ID 升序执行带版本与可编辑状态的逻辑删除，0 行立即抛冲突回滚整批
        for (IdVersionDTO item : sortedItems) {
            boolean deleted = DataScopeContextHolder.callWithWriteRules(
                () -> salesOrderRepository.removeEditable(item.id(), item.version()));
            VersionChecks.assertUpdated(deleted);
        }

        // 5. 退回的单据也是草稿，确认删除成功后再取消审批实例并清理文件
        if (approval != null) {
            SysApprovalApi targetApproval = approval;
            submitted.forEach(order -> targetApproval.cancel("sales.order.confirm", order.getId()));
        }
        sysFileApi.module(SalesFileTypes.ORDER).onBusinessRemoved(sortedIds);

        // 6. 在同一事务内写入回收站摘要并逐单记录删除操作日志
        orderedOrders.forEach(order -> sysRecycleBinApi.record(RecycleBinRecordCommandDTO.builder()
            .bizType(SalesOrderRecycleBinHandler.BIZ_TYPE)
            .bizId(order.getId())
            .bizNo(order.getBillNo())
            .bizTitle(order.getBillNo())
            .snapshotSummary(buildRecycleSnapshot(order))
            .orgId(order.getOrgId())
            .deptId(order.getDeptId())
            .build()));
        orderedOrders.forEach(order -> operationLog.delete(order.getId(), order.getBillNo())
            .record("sales.operation.order.remove"));
    }

    /**
     * 组装销售订单写入回收站时的关键只读摘要
     *
     * @param order 被删除的销售订单
     * @return {@link Map} 摘要键值映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static Map<String, Object> buildRecycleSnapshot(SalesOrder order) {
        Map<String, Object> summary = new LinkedHashMap<>();
        if (StringUtils.isNotBlank(order.getBillType())) {
            summary.put("billType", order.getBillType());
        }
        if (order.getAmount() != null) {
            summary.put("amount", order.getAmount());
        }
        if (order.getStatus() != null) {
            summary.put("status", order.getStatus().name());
        }
        if (StringUtils.isNotBlank(order.getRemark())) {
            summary.put("remark", order.getRemark());
        }
        return summary;
    }

    /**
     * 提交审批，先按 WRITE 范围与预期版本将订单从可编辑推进为待审核，再调用审批接口；
     * 若返回自动通过或无流程则按新版本推进为已审核，任意异常整单回滚不留实例、待办或通知
     *
     * @param id  订单 ID
     * @param dto 提交审批请求（必传打开单据时的版本号，可选审批人与抄送人）
     * @return {@link SysApprovalApi.Result} 提交结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    @BizTransactional
    public SysApprovalApi.Result submitApproval(Long id, SalesOrderApprovalSubmitDTO dto) {
        // 1. 查询 WRITE 范围内的订单，校验可编辑状态与版本号
        SalesOrder order = requireEditable(DataScopeContextHolder.callWithWriteRules(
            () -> salesOrderRepository.findById(id)));
        int expectedVersion = VersionChecks.assertMatches(order.getVersion(), dto.getVersion());

        // 2. 先确认审批实现可用，再按版本将订单改为待审核，冲突时直接失败且不调用审批引擎
        SysApprovalApi approvalApi = requireSysApprovalApi();
        boolean claimed = DataScopeContextHolder.callWithWriteRules(
            () -> salesOrderRepository.updateStatus(id, SalesOrderStatus.EDITABLE, SalesOrderStatus.PENDING, expectedVersion));
        VersionChecks.assertUpdated(claimed);

        // 3. 调用审批引擎；返回自动通过或无流程时按 expectedVersion + 1 推进为已审核
        SysApprovalApi.Result result = approvalApi.submit(approvalCommand(order, dto.toSelection()));
        if (result != SysApprovalApi.Result.STARTED) {
            boolean approved = DataScopeContextHolder.callWithWriteRules(
                () -> salesOrderRepository.updateStatus(id, SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED, expectedVersion + 1));
            VersionChecks.assertUpdated(approved);
        }

        operationLog.execute(id, order.getBillNo()).record(result == SysApprovalApi.Result.NO_FLOW
            ? "sales.operation.approved-without-flow" : "sales.operation.submit-approval");

        return result;
    }

    /**
     * 提交审批弹窗的准备结果：按 WRITE 范围读取一次订单，摘要和试算都基于这次读取，条件取值与提交时相同
     * <p>
     * 按可写范围读取单据准备信息，提交时会重新核对状态与版本号；读取范围与提交一致，不按 READ 范围放行
     *
     * @param id 订单 ID
     * @return {@link SalesOrderApprovalPreparationVO} 订单摘要和审批路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    public SalesOrderApprovalPreparationVO getApprovalPreparation(Long id) {
        SalesOrder order = requireEditable(DataScopeContextHolder.callWithWriteRules(() -> salesOrderRepository.findById(id)));

        return SalesOrderApprovalPreparationVO.builder()
            .document(fillAffiliationNames(salesOrderAssembler.toVO(order)))
            .preview(requireSysApprovalApi().preview(approvalCommand(order, SysApprovalApi.Selection.empty())))
            .build();
    }

    /**
     * 获取当前容器装配的审批接口，未装配审批实现时明确拒绝审批动作而不按通过处理
     *
     * @return {@link SysApprovalApi} 审批服务入口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private SysApprovalApi requireSysApprovalApi() {
        SysApprovalApi flowApprovalApi = flowApprovalApiProvider.getIfAvailable();
        if (flowApprovalApi == null) {
            throw BizException.i18n("sales.order.approval.unavailable");
        }
        return flowApprovalApi;
    }

    /**
     * 组装提交审批的命令，提交和试算共用，条件取值只在这里维护
     *
     * @param order     订单
     * @param selection 发起人选择的审批人与抄送人
     * @return {@link SysApprovalApi.Command} 提交命令
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private static SysApprovalApi.Command approvalCommand(SalesOrder order, SysApprovalApi.Selection selection) {
        Map<String, Object> variables = new java.util.LinkedHashMap<>();
        variables.put("amount", order.getAmount());
        variables.put(CodeVariables.BILL_TYPE, order.getBillType());
        return new SysApprovalApi.Command("sales.order.confirm", order.getId(), order.getBillNo(),
            order.getOrgId(), order.getDeptId(), variables, selection);
    }

    @Override
    public String approvalMatter() {
        return "sales.order.confirm";
    }

    /**
     * 接收下单审批的结果，按“待审核 → 目标状态”修改订单；来源状态不符时不改
     *
     * @param event 审批结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    @Override
    public void confirmApproval(SysApprovalApi.Event event) {
        switch (event.status()) {
            case APPROVED ->
                salesOrderRepository.updateStatus(event.businessId(), SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.APPROVED);
            // 终止按拒绝处理
            case REJECTED, TERMINATED ->
                salesOrderRepository.updateStatus(event.businessId(), SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.REJECTED);
            // 退回到发起人、撤销后回到草稿，发起人可以修改后重新提交
            case BACK_TO_INITIATOR ->
                salesOrderRepository.updateStatus(event.businessId(), SalesOrderStatus.IN_APPROVAL, SalesOrderStatus.DRAFT);
            // 仍在审批中，订单状态不变
            case IN_PROGRESS -> {
            }
        }
    }

    /**
     * 为审批详情加载订单，并填好组织和部门名称；由审批实现按审批查看权限放行，在关闭数据权限的上下文中调用
     *
     * @param id 订单 ID
     * @return {@link SalesOrderVO} 订单详情，订单已删除时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    @Override
    public SalesOrderVO loadApprovalDocument(Long id) {
        return getById(id);
    }

    /**
     * 按 ID 查询订单，并填好组织和部门名称；审批详情直接显示
     *
     * @param id 订单 ID
     * @return {@link SalesOrderVO} 订单详情，订单不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @Override
    public SalesOrderVO getById(Long id) {
        return fillAffiliationNames(super.getById(id));
    }

    /**
     * 读取本批导出行及组织、部门名称，导出模块按需排列顺序
     *
     * @param ids 按导出顺序排列的订单 ID
     * @return {@link List} 补全组织和部门名称的订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    public List<SalesOrderVO> listExportRows(List<Long> ids) {
        var rows = salesOrderRepository.findVOByIds(ids);
        if (rows.size() != ids.size()) {
            throw BizException.i18n("common.row.not-accessible");
        }

        Set<Long> orgIds = new LinkedHashSet<>();
        Set<Long> deptIds = new LinkedHashSet<>();
        for (SalesOrderVO row : rows) {
            orgIds.add(row.getOrgId());
            deptIds.add(row.getDeptId());
        }
        var orgNames = sysOrgAffiliationApi.mapOrgNames(orgIds);
        var deptNames = sysOrgAffiliationApi.mapDeptNames(deptIds);

        // 模板能直接读取订单对象，每批只解析一次需要清空的属性
        var visibleKeys = fieldPermissionAuthorizer.visibleCustomFieldKeys(SalesDataResources.ORDER);
        var hiddenKeys = FieldPermissionAuthorizer.hiddenFieldKeys(
            fieldPermissionAuthorizer.getResourceLevels(SalesDataResources.ORDER));
        var setters = hiddenKeys.stream()
            .filter(key -> !key.startsWith(FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX))
            .map(key -> BeanUtils.getPropertyDescriptor(SalesOrderVO.class, key))
            .filter(property -> property != null && !property.getPropertyType().isPrimitive())
            .map(PropertyDescriptor::getWriteMethod)
            .filter(Objects::nonNull)
            .toList();

        rows.forEach(row -> {
            row.setOrgName(orgNames.get(row.getOrgId()));
            row.setDeptName(deptNames.get(row.getDeptId()));
            setters.forEach(setter -> ReflectionUtils.invokeMethod(setter, row, (Object) null));
            if (visibleKeys.isPresent()) {
                // 可见字段即使还没有值，也要保留模板占位符
                Map<String, Object> source = Objects.requireNonNullElse(row.getExtFields(), Map.of());
                Map<String, Object> values = new LinkedHashMap<>();
                visibleKeys.get().forEach(key -> values.put(key, source.get(key)));
                row.setExtFields(values);
            } else {
                row.setExtFields(FieldPermissionAuthorizer.parseAndFilterExtFields(
                    row.getExtFields(), null, hiddenKeys).orElse(Map.of()));
            }
        });
        return rows;
    }

    /**
     * 查询当前用户数据权限范围内的销售订单工作台概览（状态分布、本月新建订单金额与近 7 日下单趋势）
     *
     * @return {@link SalesOrderDashboardSummaryVO} 销售订单工作台概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public SalesOrderDashboardSummaryVO getDashboardSummary() {
        // 1. 校验租户工作区身份，并按当前用户时区换算本月与近 7 日统计起点
        WorkspaceContextGuard.assertTenant();
        ZoneId zone = UserContextHolder.zoneId();
        LocalDate today = LocalDate.now(zone);
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(zone).toInstant();
        LocalDate trendStart = today.minusDays(DASHBOARD_TREND_DAYS - 1L);
        Instant trendSince = trendStart.atStartOfDay(zone).toInstant();

        // 2. 查询数据权限范围内的订单汇总指标、每日趋势及金额字段查看权限
        boolean amountHidden = fieldPermissionAuthorizer
            .getLevel(SalesDataResources.ORDER, "amount") == FieldPermissionLevel.HIDDEN;
        SalesOrderDashboardMetrics metrics = salesOrderRepository.findDashboardMetrics(monthStart);
        List<SalesOrderDailyTrend> rows = salesOrderRepository.findDailyOrderTrend(trendSince, zone.getId());
        Map<LocalDate, SalesOrderDailyTrend> byDate = rows.stream()
            .filter(row -> row.date() != null)
            .collect(Collectors.toMap(SalesOrderDailyTrend::date, Function.identity(), (_, right) -> right));

        // 3. 补齐连续 7 日趋势数据（金额隐藏时返回 null），并组装概览视图返回
        List<SalesOrderDashboardSummaryVO.DailyTrend> recentTrend = DateTimeUtils.fillDailySeries(
            trendStart, DASHBOARD_TREND_DAYS, day -> {
                SalesOrderDailyTrend row = Objects.requireNonNullElseGet(
                    byDate.get(day), () -> SalesOrderDailyTrend.empty(day));
                return SalesOrderDashboardSummaryVO.DailyTrend.builder()
                    .date(day.toString())
                    .orderCount(row.orderCount())
                    .amount(amountHidden ? null : row.amount())
                    .build();
            });

        return SalesOrderDashboardSummaryVO.builder()
            .totalCount(metrics.totalCount())
            .draftCount(metrics.draftCount())
            .pendingCount(metrics.pendingCount())
            .approvedCount(metrics.approvedCount())
            .rejectedCount(metrics.rejectedCount())
            .monthOrderCount(metrics.monthOrderCount())
            .monthAmount(amountHidden ? null : metrics.monthAmount())
            .recentTrend(recentTrend)
            .build();
    }

    /**
     * 复制销售订单查询条件并清空隐藏的单据类型筛选条件，避免原地修改调用方传入的参数对象
     *
     * @param source 原始查询参数
     * @return {@link SalesOrderQueryDTO} 不含单据类型筛选的查询参数副本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static SalesOrderQueryDTO copyWithoutBillType(SalesOrderQueryDTO source) {
        SalesOrderQueryDTO copy = new SalesOrderQueryDTO();
        copy.setPageNo(source.getPageNo());
        copy.setPageSize(source.getPageSize());
        copy.setOrder(source.getOrder());
        copy.setFilter(source.getFilter());
        copy.setSorting(source.getSorting());
        copy.setBillNo(source.getBillNo());
        copy.setOrgId(source.getOrgId());
        copy.setDeptId(source.getDeptId());
        return copy;
    }

    /**
     * 批量创建时用于去重校验的组织与部门归属组合
     *
     * @param orgId  组织 ID
     * @param deptId 部门 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private record OrgDeptPair(Long orgId, Long deptId) {
    }

    /**
     * 填写组织和部门名称，审批人不一定能读组织接口
     *
     * @param order 订单，可以为空
     * @return {@link SalesOrderVO} 同一对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private SalesOrderVO fillAffiliationNames(SalesOrderVO order) {
        if (order == null) {
            return null;
        }

        order.setOrgName(sysOrgAffiliationApi.mapOrgNames(List.of(order.getOrgId())).get(order.getOrgId()));
        order.setDeptName(sysOrgAffiliationApi.mapDeptNames(List.of(order.getDeptId())).get(order.getDeptId()));

        return order;
    }

    /**
     * 订单必须在当前用户的修改范围内，且处于草稿或已拒绝
     *
     * @param order 按 WRITE 范围取到的订单
     * @return {@link SalesOrder} 原订单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-31
     */
    private static SalesOrder requireEditable(SalesOrder order) {
        if (order == null) {
            throw BizException.i18n("common.row.not-accessible");
        }
        order.assertEditable();
        return order;
    }
}
