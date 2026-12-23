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

package cn.zclabs.panova.modules.log.application.service;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.security.BizAccessProvider;
import cn.zclabs.panova.modules.log.application.assembler.LogOperationHistoryAssembler;
import cn.zclabs.panova.modules.log.application.dto.LogQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationHistoryQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationRequestQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogFieldChangeSanitizer;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationHistoryVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationRelatedChangeVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationRequestVO;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChangeTableCount;
import cn.zclabs.panova.modules.log.domain.entity.LogOperation;
import cn.zclabs.panova.modules.log.domain.entity.LogOperationTimelineEntry;
import cn.zclabs.panova.modules.log.domain.model.LogFieldChange;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;
import cn.zclabs.panova.modules.log.domain.policy.LogQueryRangePolicy;
import cn.zclabs.panova.modules.log.domain.repository.LogApiRepository;
import cn.zclabs.panova.modules.log.domain.repository.LogDataChangeRepository;
import cn.zclabs.panova.modules.log.domain.repository.LogOperationRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 按 {@link BizAccessProvider} 的单据权限查询操作记录，并合并同一请求的数据变更
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Service
@RequiredArgsConstructor
public class LogOperationHistoryService {

    private final List<BizAccessProvider> accessProviders;

    private final LogApiRepository logApiRepository;
    private final LogDataChangeRepository logDataChangeRepository;
    private final LogOperationRepository logOperationRepository;

    private final LogQueryGuard logQueryGuard;

    private final LogFieldChangeSanitizer logFieldChangeSanitizer;

    private final LogOperationHistoryAssembler logOperationHistoryAssembler;

    /**
     * 分页读取单据的操作记录，并入未经系统的直接修改，补上每次修改的字段和同一请求的其他变更
     *
     * @param query 单据 ID、操作类型、时间范围和分页条件
     * @return {@link RPage} 操作记录，按记录时间倒序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public RPage<LogOperationHistoryVO> page(LogOperationHistoryQueryDTO query) {
        // 1. 先确认能读取单据；时间范围缺省为最近 90 天，租户范围取当前工作区
        checkReadable(query.getBizId());
        String bizId = String.valueOf(query.getBizId());
        List<Instant> recordedAt = LogQueryDTO.rangeOrDefault(query.getRecordedAt(),
            LogQueryRangePolicy.HISTORY_DEFAULT_LOOKBACK_DAYS);
        LogQueryScope scope = logQueryGuard.currentScope();
        RPage<LogOperationTimelineEntry> page = logOperationRepository.findPageBizTimeline(query, recordedAt, scope);

        // 2. 同一追踪标识下选出用于显示修改项的操作，再按这些追踪标识批量读取变更并按字段权限裁剪
        Map<String, LogOperationTimelineEntry> owners = ownersByTrace(page.data());
        Map<String, LogFieldChangeSanitizer.SanitizeRule> ruleCache = new HashMap<>();
        TraceChanges traceChanges = owners.isEmpty()
            ? TraceChanges.EMPTY : findTraceChanges(bizId, owners.values(), scope, ruleCache);
        Set<UUID> ownerIds = owners.values().stream().map(LogOperationTimelineEntry::id).collect(Collectors.toSet());

        // 3. 直接修改的取值在自身记录里；操作记录的修改项来自同一请求，同样按查看人权限裁剪
        return page.map(entry -> {
            if (entry.directChange()) {
                List<LogFieldChange> directChanges = parseVisibleChanges(
                    entry.tableName(), entry.changes(), ruleCache);
                return logOperationHistoryAssembler.toItem(entry, directChanges, List.of());
            }
            if (!ownerIds.contains(entry.id())) {
                return logOperationHistoryAssembler.toItem(entry, List.of(), List.of());
            }
            return logOperationHistoryAssembler.toItem(entry,
                traceChanges.changes().getOrDefault(entry.traceId(), List.of()),
                traceChanges.related().getOrDefault(entry.traceId(), List.of()));
        });
    }

    /**
     * 读取触发单据某条操作的接口请求；操作不存在、不在当前租户或不属于该单据时按查不到处理
     *
     * @param query 单据 ID 和操作 ID，操作 ID 取自 {@link #page} 的结果
     * @return {@link LogOperationRequestVO} 接口请求摘要；操作没有关联接口日志（如定时任务、消息消费）时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    public LogOperationRequestVO getOperationRequest(LogOperationRequestQueryDTO query) {
        // 1. 先确认能读取单据；操作须在当前租户内且属于本单据，否则一律按查不到处理，不透露它属于哪张单据
        checkReadable(query.getBizId());
        String bizId = String.valueOf(query.getBizId());
        LogQueryScope scope = logQueryGuard.currentScope();
        LogOperation operation = logOperationRepository.findOperation(query.getOperationId(), scope)
            .filter(found -> bizId.equals(found.bizId()))
            .orElseThrow(() -> BizException.i18n("log.query.not-found"));
        if (operation.apiLogId() == null) {
            return null;
        }

        // 2. 接口日志在请求结束时写入，按操作记录时间前后放宽查询范围；查不到时返回已有的时间和客户端 IP
        Duration window = Duration.ofHours(LogQueryRangePolicy.API_LOG_WINDOW_HOURS);
        List<Instant> range = List.of(operation.recordedAt().minus(window), operation.recordedAt().plus(window));
        return logApiRepository.findApi(operation.apiLogId(), range, scope)
            .map(logOperationHistoryAssembler::toRequest)
            .orElseGet(() -> expiredRequest(operation, scope));
    }

    /**
     * 接口日志过期后的请求摘要：时间取操作发生时间，客户端 IP 取同一请求对本单据的数据变更
     *
     * @param operation 已确认属于本单据的操作
     * @param scope     可见范围
     * @return {@link LogOperationRequestVO} 只含时间和客户端 IP 的请求摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private LogOperationRequestVO expiredRequest(LogOperation operation, LogQueryScope scope) {
        // 附件操作不改单据主表，没有可借用 IP 的数据变更
        Optional<LogDataChange> change = Optional.empty();
        if (!isAttachment(operation.operationType()) && StringUtils.isNotBlank(operation.traceId())) {
            Duration tolerance = Duration.ofHours(LogQueryRangePolicy.TRACE_CHANGE_WINDOW_HOURS);
            change = logDataChangeRepository.findDataChangeByTraces(List.of(operation.traceId()),
                    operation.bizId(), List.of(operation.recordedAt().minus(tolerance),
                        operation.recordedAt().plus(tolerance)), scope)
                .stream().filter(found -> StringUtils.isNotBlank(found.clientIp())).findFirst();
        }
        return LogOperationRequestVO.builder()
            .clientIp(change.map(LogDataChange::clientIp).orElse(null))
            .clientRegion(change.map(LogDataChange::clientRegion).orElse(null))
            .occurredAt(operation.occurredAt())
            .expired(true)
            .build();
    }

    /**
     * 逐个询问业务模块能否读取该单据；都不能读取时按查不到处理，不区分单据不存在和无权读取
     *
     * @param bizId 单据 ID
     * @throws BizException 没有业务模块能读取该单据时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private void checkReadable(Long bizId) {
        if (accessProviders.stream().noneMatch(provider -> provider.canRead(bizId))) {
            throw BizException.i18n("common.not-found");
        }
    }

    /**
     * 按追踪标识选出用于显示修改项的操作：优先非附件类操作，同类取最早记录的一条；没有追踪标识的操作不参与
     *
     * @param entries 本页时间线
     * @return {@link Map} 追踪标识到操作的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static Map<String, LogOperationTimelineEntry> ownersByTrace(List<LogOperationTimelineEntry> entries) {
        Comparator<LogOperationTimelineEntry> preference = Comparator
            .comparing((LogOperationTimelineEntry entry) -> isAttachment(entry.operationType()))
            .thenComparing(LogOperationTimelineEntry::recordedAt)
            .thenComparing(LogOperationTimelineEntry::id);
        return entries.stream()
            .filter(entry -> !entry.directChange() && StringUtils.isNotBlank(entry.traceId()))
            .collect(Collectors.toMap(LogOperationTimelineEntry::traceId, Function.identity(),
                (left, right) -> preference.compare(left, right) <= 0 ? left : right, LinkedHashMap::new));
    }

    /**
     * 读取这些操作所在请求对本单据的修改和对其他数据的变更行数，时间窗为操作记录时间前后各放宽一段
     *
     * @param bizId     单据 ID
     * @param owners    用于显示修改项的操作
     * @param scope     可见范围
     * @param ruleCache 单次分页内按表名复用的裁剪规则缓存
     * @return {@link TraceChanges} 按追踪标识分组的修改项和关联变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private TraceChanges findTraceChanges(String bizId, Collection<LogOperationTimelineEntry> owners,
                                          LogQueryScope scope, Map<String, LogFieldChangeSanitizer.SanitizeRule> ruleCache) {
        // 1. 变更先于操作日志写入，按本页操作的记录时间前后放宽，避免扫描整个查询范围的分区
        Duration tolerance = Duration.ofHours(LogQueryRangePolicy.TRACE_CHANGE_WINDOW_HOURS);
        Instant start = owners.stream().map(LogOperationTimelineEntry::recordedAt).min(Instant::compareTo)
            .orElseThrow().minus(tolerance);
        Instant end = owners.stream().map(LogOperationTimelineEntry::recordedAt).max(Instant::compareTo)
            .orElseThrow().plus(tolerance);
        List<String> traceIds = owners.stream().map(LogOperationTimelineEntry::traceId).toList();

        // 2. 本单据的修改按请求合并字段并按权限裁剪；其他数据只取表名和行数
        Map<String, List<LogFieldChange>> changes = logDataChangeRepository
            .findDataChangeByTraces(traceIds, bizId, List.of(start, end), scope)
            .stream()
            .collect(Collectors.groupingBy(LogDataChange::traceId, LinkedHashMap::new, Collectors.toList()))
            .entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, group -> mergeByField(group.getValue(), ruleCache)));
        Map<String, List<LogOperationRelatedChangeVO>> related = logDataChangeRepository
            .countOtherRowsByTraces(traceIds, bizId, List.of(start, end), scope)
            .stream()
            .collect(Collectors.groupingBy(LogDataChangeTableCount::traceId, LinkedHashMap::new,
                Collectors.mapping(logOperationHistoryAssembler::toRelatedChange, Collectors.toList())));
        return new TraceChanges(changes, related);
    }

    /**
     * 合并同一请求对同一行的多次变更，并按当前查看人字段权限移除隐藏列
     * 每个字段取第一次的旧值和最后一次的新值，按首次出现的顺序排列
     *
     * @param changes   按记录时间正序的变更
     * @param ruleCache 按表名复用的裁剪规则缓存
     * @return {@link List} 合并且剔除隐藏列后的字段变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private List<LogFieldChange> mergeByField(List<LogDataChange> changes,
                                              Map<String, LogFieldChangeSanitizer.SanitizeRule> ruleCache) {
        Map<String, LogFieldChange> merged = new LinkedHashMap<>();
        // 1. 解析每条变更明细并按表名缓存执行固定列与扩展字段裁剪
        changes.stream()
            .flatMap(change -> parseVisibleChanges(change.tableName(), change.changes(), ruleCache).stream())
            // 2. 合并同一请求内同一字段的多次变更，保留首次旧值、末次新值及脱敏标记并集
            .forEach(field -> merged.merge(field.field(), field, (first, last) -> LogFieldChange.builder()
                .field(first.field())
                .valueType(last.valueType())
                .before(first.before())
                .after(last.after())
                .beforePresent(first.beforePresent())
                .afterPresent(last.afterPresent())
                .masked(BooleanUtils.isTrue(first.masked()) || BooleanUtils.isTrue(last.masked()))
                .build()));

        // 3. 按首次出现顺序返回不可变字段变更列表
        return List.copyOf(merged.values());
    }

    /**
     * 解析单条数据变更明细并按当前查看人的表级字段权限规则裁剪
     *
     * @param tableName  物理表名
     * @param rawChanges 原始变更明细 JSON 文本
     * @param ruleCache  单次分页内按表名复用的裁剪规则缓存
     * @return {@link List} 裁剪后的字段变更列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private List<LogFieldChange> parseVisibleChanges(String tableName, String rawChanges,
                                                     Map<String, LogFieldChangeSanitizer.SanitizeRule> ruleCache) {
        LogFieldChangeSanitizer.SanitizeRule rule = ruleCache.computeIfAbsent(
            tableName, logFieldChangeSanitizer::sanitizeRule);
        return logFieldChangeSanitizer.sanitizeFieldChanges(LogFieldChange.parseAll(rawChanges), rule);
    }

    /**
     * 判断是否为附件类操作，附件操作不改单据主表，不显示修改项
     *
     * @param operationType 操作类型
     * @return {@code boolean} 上传或删除附件时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static boolean isAttachment(OperationType operationType) {
        return operationType == OperationType.FILE_UPLOAD || operationType == OperationType.FILE_REMOVE;
    }

    /**
     * 按追踪标识分组的修改项和关联变更
     *
     * @param changes 本单据被修改的字段
     * @param related 同一请求中其他数据的变更数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private record TraceChanges(Map<String, List<LogFieldChange>> changes,
                                Map<String, List<LogOperationRelatedChangeVO>> related) {
        /**
         * 不需要读取变更时使用的空结果
         */
        private static final TraceChanges EMPTY = new TraceChanges(Map.of(), Map.of());
    }
}
