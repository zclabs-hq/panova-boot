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
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CsvUtils;
import cn.zclabs.panova.common.util.Utf8Utils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.enums.*;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRecordCommandDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysAnnouncementAssembler;
import cn.zclabs.panova.modules.system.application.dto.announcement.*;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.*;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageSceneVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.enums.MessageInboxKind;
import cn.zclabs.panova.modules.system.domain.enums.MessageReceiverType;
import cn.zclabs.panova.modules.system.domain.event.MessageInboxChangedEvent;
import cn.zclabs.panova.modules.system.domain.model.VisibleAnnouncement;
import cn.zclabs.panova.modules.system.domain.policy.MessageContentPolicy;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.domain.valueobject.AnnouncementAudience;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageHtmlSanitizer;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import cn.zclabs.panova.modules.system.infrastructure.recyclebin.SysAnnouncementRecycleBinHandler;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.google.common.base.Suppliers;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 管理公告发布、阅读与回执
 * 可见范围按当前发布配置计算，锁定公告再与发布名单取交集；平台公告的个人记录跨租户共用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Service
@RequiredArgsConstructor
public class SysAnnouncementService {

    /**
     * 平台工作区在人员分组中的键，租户使用自己的 ID
     */
    private static final Long PLATFORM_KEY = 0L;

    /**
     * 附件数量上限
     */
    private static final int ATTACHMENT_MAX = 20;

    /**
     * 两次提醒未读的最短间隔
     */
    private static final Duration REMIND_INTERVAL = Duration.ofMinutes(10);

    /**
     * 后台每轮最多发布的预约公告数
     */
    private static final int PUBLISH_BATCH = 20;

    /**
     * 摘要为空时从正文截取的长度
     */
    private static final int AUTO_SUMMARY_MAX = 120;

    /**
     * 阅读名单每页上限，与服务端表格的分页上限一致
     */
    private static final long READER_PAGE_SIZE_MAX = 200;

    /**
     * 可见范围缓存的有效期，人员和组织变化最长延迟一个有效期生效
     */
    private static final Duration AUDIENCE_CACHE_TTL = Duration.ofSeconds(60);

    /**
     * 可见范围缓存的最大条目数，一条对应一个公告在一个工作区的范围
     */
    private static final long AUDIENCE_CACHE_MAX_SIZE = 2000;

    /**
     * 公告在某个工作区当前的可见范围，短时缓存，避免公告栏每次刷新都重新展开全部范围；
     * 面向全体成员时只存排除名单，不存整个工作区的成员；人员和组织变化最多延迟一个缓存周期生效
     */
    private final Cache<String, AnnouncementAudience> audienceCache = Caffeine.newBuilder()
        .expireAfterWrite(AUDIENCE_CACHE_TTL)
        .maximumSize(AUDIENCE_CACHE_MAX_SIZE)
        .build();

    private final SysAnnouncementRepository sysAnnouncementRepository;
    private final SysDeptRepository sysDeptRepository;
    private final SysMessageDeliveryRepository sysMessageDeliveryRepository;
    private final SysMessageRepository sysMessageRepository;
    private final SysRoleRepository sysRoleRepository;
    private final SysTenantRepository sysTenantRepository;
    private final SysUserRepository sysUserRepository;

    private final OperationLogRecorder operationLog;

    private final SysAnnouncementAssembler sysAnnouncementAssembler;

    private final SysFileService sysFileService;
    private final SysMessageSceneService sysMessageSceneService;
    private final SysMessageService sysMessageService;
    private final SysRecycleBinService sysRecycleBinService;

    private final SysCodeRuleApi sysCodeRuleApi;

    private final ApplicationEventPublisher eventPublisher;
    private final MessageHtmlSanitizer messageHtmlSanitizer;

    // ---------------------------------------------------------------- 管理端

    /**
     * 分页查询当前工作区的公告
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 公告，列表不含附件明细
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public RPage<SysAnnouncementVO> page(SysAnnouncementQueryDTO queryDTO) {
        return sysAnnouncementRepository.findPage(UserContextHolder.tenantId(), queryDTO);
    }

    /**
     * 查询当前工作区的一条公告，附带附件明细
     *
     * @param id 公告 ID
     * @return {@link SysAnnouncementVO} 公告
     * @throws BizException 公告不存在时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysAnnouncementVO getById(Long id) {
        SysAnnouncement announcement = requireOwn(id);
        SysAnnouncementVO vo = sysAnnouncementRepository.findVOById(announcement.getTenantId(), id);
        vo.setAttachments(attachments(announcement.getTenantId(), announcement.getAttachmentFileIds()));
        return vo;
    }

    /**
     * 新建草稿；定时发布时间只保存，点“发布”后才进入预约
     *
     * @param saveDTO 公告内容
     * @return {@link SysAnnouncementSaveResultVO} 新建公告的 ID 与版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public SysAnnouncementSaveResultVO create(SysAnnouncementSaveDTO saveDTO) {
        SysAnnouncement announcement = new SysAnnouncement();
        announcement.setTenantId(UserContextHolder.tenantId());
        announcement.setStatus(AnnouncementStatus.DRAFT);
        applyContent(announcement, saveDTO);
        applyScope(announcement, saveDTO);
        announcement.validateTimes(Instant.now());
        sysAnnouncementRepository.save(announcement);
        operationLog.create(announcement.getId(), null)
            .record("system.operation.announcement.create");
        return new SysAnnouncementSaveResultVO(announcement.getId(),
            Objects.requireNonNullElse(announcement.getVersion(), 0));
    }

    /**
     * 修改公告：草稿和预约可以修改全部字段，预约修改后按新的定时发布时间重新安排；
     * 已发布公告只修正内容类字段，发布范围、锁定接收人、阅读要求和回执截止保持不变
     *
     * @param id      公告 ID
     * @param saveDTO 公告内容
     * @return {@link SysAnnouncementSaveResultVO} 公告 ID 与新版本号
     * @throws BizException 状态不允许修改、内容不合法、缺失版本或已被他人修改时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public SysAnnouncementSaveResultVO update(Long id, SysAnnouncementSaveDTO saveDTO) {
        // 1. 核对公告归属与版本号，避免版本为空跳过乐观锁
        SysAnnouncement announcement = requireOwn(id);
        int expectedVersion = VersionChecks.assertMatches(announcement.getVersion(), saveDTO.version());
        Instant now = Instant.now();

        // 2. 按发布状态限定可修改字段，再校验时间并保存
        switch (announcement.getStatus()) {
            case DRAFT, SCHEDULED -> {
                // 发布前允许修改范围；修改预约后清除上次发布错误
                applyContent(announcement, saveDTO);
                applyScope(announcement, saveDTO);
                if (announcement.getStatus() == AnnouncementStatus.SCHEDULED) {
                    if (announcement.getScheduledAt() == null) {
                        throw BizException.i18n("message.announcement.schedule.required");
                    }
                    announcement.setPublishError(null);
                }
                announcement.validateTimes(now);
                VersionChecks.assertUpdated(sysAnnouncementRepository.update(announcement));
            }
            case PUBLISHED -> {
                // 发布后只修正内容，发布范围保持原值，并在提交后清除可见人员缓存
                applyContent(announcement, saveDTO);
                announcement.validatePublishedTimes(now);
                VersionChecks.assertUpdated(sysAnnouncementRepository.update(announcement));
                AfterCommitAction.run(audienceCache::invalidateAll);
            }
            default -> throw BizException.i18n("message.announcement.edit.denied");
        }
        operationLog.update(id, announcement.getAnnouncementNo())
            .record("system.operation.announcement.update");
        int nextVersion = announcement.getVersion() != null ? announcement.getVersion() : expectedVersion + 1;
        return new SysAnnouncementSaveResultVO(id, nextVersion);
    }

    /**
     * 按预期版本删除草稿；预约须先取消，已发布的公告只能撤回
     *
     * @param id      公告 ID
     * @param version 乐观锁版本号
     * @throws BizException 不是草稿、缺版本或已被他人修改时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public void remove(Long id, Integer version) {
        SysAnnouncement announcement = requireOwn(id);
        int expectedVersion = VersionChecks.assertMatches(announcement.getVersion(), version);
        if (announcement.getStatus() != AnnouncementStatus.DRAFT) {
            throw BizException.i18n("message.announcement.remove.denied");
        }
        VersionChecks.assertUpdated(sysAnnouncementRepository.removeDraft(announcement.getTenantId(), id, expectedVersion));
        sysRecycleBinService.record(RecycleBinRecordCommandDTO.builder()
            .bizType(SysAnnouncementRecycleBinHandler.BIZ_TYPE)
            .bizId(id)
            .bizNo(announcement.getAnnouncementNo())
            .bizTitle(announcement.getTitle())
            .snapshotSummary(buildRecycleSnapshot(announcement))
            .deptId(announcement.getPublishDeptId())
            .build());
        operationLog.delete(id, announcement.getAnnouncementNo())
            .record("system.operation.announcement.remove");
    }

    /**
     * 组装公告写入回收站时的关键只读摘要，仅保留非空字段
     *
     * @param announcement 被删除的草稿公告
     * @return {@link Map} 摘要键值映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Map<String, Object> buildRecycleSnapshot(SysAnnouncement announcement) {
        Map<String, Object> summary = new LinkedHashMap<>();
        if (StringUtils.isNotBlank(announcement.getSectionCode())) {
            summary.put("sectionCode", announcement.getSectionCode());
        }
        if (announcement.getUrgency() != null) {
            summary.put("urgency", announcement.getUrgency().name());
        }
        if (announcement.getStatus() != null) {
            summary.put("status", announcement.getStatus().name());
        }
        if (StringUtils.isNotBlank(announcement.getPublishDeptName())) {
            summary.put("publishDeptName", announcement.getPublishDeptName());
        }
        if (StringUtils.isNotBlank(announcement.getSummary())) {
            summary.put("summary", announcement.getSummary());
        }
        return summary;
    }

    /**
     * 发布草稿：有定时发布时间且未到时进入预约，否则立即发布
     * 立即发布在同一事务中生成编号、发布消息和锁定名单，全部成功后才对外可见
     *
     * @param id      公告 ID
     * @param version 乐观锁版本号
     * @throws BizException 不是草稿、配置不合法、缺版本或已被他人修改时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public void publish(Long id, Integer version) {
        // 1. 核对公告归属与版本，避免基于旧版本发布
        SysAnnouncement announcement = requireOwn(id);
        int expectedVersion = VersionChecks.assertMatches(announcement.getVersion(), version);
        if (announcement.getStatus() != AnnouncementStatus.DRAFT) {
            throw BizException.i18n("message.announcement.publish.denied");
        }

        // 2. 按本次发布时间检查有效期和发布范围
        Instant now = Instant.now();
        announcement.validateTimes(now);
        validateScope(announcement);

        // 3. 未到定时时间则按状态+版本登记预约，否则在当前事务内立即发布
        if (announcement.getScheduledAt() != null && announcement.getScheduledAt().isAfter(now)) {
            VersionChecks.assertUpdated(sysAnnouncementRepository.updateScheduleDraft(
                announcement.getTenantId(), id, expectedVersion));
            operationLog.execute(id, null)
                .record("system.operation.announcement.schedule");
            return;
        }

        publishNow(announcement, now, AnnouncementStatus.DRAFT, expectedVersion);
    }

    /**
     * 按预期版本取消预约，公告回到草稿
     *
     * @param id      公告 ID
     * @param version 乐观锁版本号
     * @throws BizException 不是预约状态、缺版本或已被他人修改时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public void cancelSchedule(Long id, Integer version) {
        SysAnnouncement announcement = requireOwn(id);
        int expectedVersion = VersionChecks.assertMatches(announcement.getVersion(), version);
        if (announcement.getStatus() != AnnouncementStatus.SCHEDULED) {
            throw BizException.i18n("message.announcement.cancel.denied");
        }
        VersionChecks.assertUpdated(sysAnnouncementRepository.updateCancelSchedule(
            announcement.getTenantId(), id, expectedVersion));
        operationLog.execute(id, announcement.getAnnouncementNo())
            .record("system.operation.announcement.cancel-schedule");
    }

    /**
     * 按预期版本撤回已发布的公告，从个人列表移除；已经发出的邮件和短信无法收回，其中的链接会重新鉴权
     *
     * @param id      公告 ID
     * @param reason  撤回原因
     * @param version 乐观锁版本号
     * @throws BizException 不是已发布状态、缺版本或已被他人修改时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public void withdraw(Long id, String reason, Integer version) {
        // 1. 核对归属、版本和来源状态，撤回前保留原可见人员名单
        SysAnnouncement announcement = requireOwn(id);
        int expectedVersion = VersionChecks.assertMatches(announcement.getVersion(), version);
        if (announcement.getStatus() != AnnouncementStatus.PUBLISHED) {
            throw BizException.i18n("message.announcement.withdraw.denied");
        }
        Map<Long, Set<Long>> audience = audience(announcement);

        // 2. 按来源状态与版本条件写入撤回状态，成功后提示原可见人员刷新并记录原因
        String trimmedReason = StringUtils.trim(reason);
        VersionChecks.assertUpdated(sysAnnouncementRepository.updateWithdraw(
            announcement.getTenantId(), id, trimmedReason, Instant.now(), expectedVersion));
        notifyChanged(audience);
        operationLog.execute(id, announcement.getAnnouncementNo())
            .reason(StringUtils.trimToNull(reason))
            .record("system.operation.announcement.withdraw");
    }

    /**
     * 再次发布：把已过期或已撤回的公告复制成新草稿，编号、阅读和回执都重新记录；
     * 已经过去的时间不再沿用
     *
     * @param id      公告 ID
     * @param version 源公告乐观锁版本号
     * @return {@link Long} 新草稿 ID
     * @throws BizException 状态不是已过期或已撤回、缺版本或已被他人修改时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public Long republish(Long id, Integer version) {
        SysAnnouncement source = requireOwn(id);
        VersionChecks.assertMatches(source.getVersion(), version);
        if (source.getStatus() != AnnouncementStatus.EXPIRED && source.getStatus() != AnnouncementStatus.WITHDRAWN) {
            throw BizException.i18n("message.announcement.republish.denied");
        }
        // 只复用仍然可以读取的附件，原公告的附件引用保持不变
        Set<Long> readable = sysFileService.getInternalFileMap(source.getAttachmentFileIds(), source.getTenantId()).keySet();
        List<Long> attachmentFileIds = source.getAttachmentFileIds().stream().filter(readable::contains).toList();
        SysAnnouncement copy = sysAnnouncementAssembler.toRepublishDraft(source, attachmentFileIds, Instant.now());
        sysAnnouncementRepository.save(copy);
        operationLog.create(copy.getId(), null)
            .record("system.operation.announcement.republish");
        return copy.getId();
    }

    /**
     * 上传公告附件，返回的文件 ID 随公告保存后才构成附件引用
     *
     * @param name  原始文件名
     * @param input 文件内容，由调用方关闭
     * @return {@link SysFileVO} 登记后的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysFileVO createAttachment(String name, InputStream input) {
        SysFileUploadDTO dto = SysFileUploadDTO.builder()
            .name(name)
            .businessModule(SystemFileTypes.ANNOUNCEMENT.module())
            .businessType(SystemFileTypes.ANNOUNCEMENT.type())
            .build();
        return sysFileService.create(dto, input);
    }

    /**
     * 管理员读取本工作区公告的附件；按管理权限授权，不检查个人可见范围
     *
     * @param id     公告 ID
     * @param fileId 文件 ID
     * @return {@link FileContentDTO} 原件流，由调用方关闭
     * @throws BizException 文件不在公告的附件清单中或已不可读取时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public FileContentDTO getAttachmentContent(Long id, Long fileId) {
        return openAttachment(requireOwn(id), fileId);
    }

    /**
     * 阅读情况：全体汇总与当前页名单共用一次范围计算和阅读记录查询
     *
     * @param id       公告 ID
     * @param queryDTO 人员筛选与分页条件
     * @return {@link SysAnnouncementStatsVO} 汇总人数与当前页人员
     * @throws BizException 公告尚未发布时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysAnnouncementStatsVO getStats(Long id, SysAnnouncementReaderQueryDTO queryDTO) {
        return collectStats(id, queryDTO, false);
    }

    /**
     * 统计和导出使用相同的阅读状态计算规则；页面只补查当前页人员资料，导出才加载完整名单
     *
     * @param id        公告 ID
     * @param queryDTO  筛选与分页条件，导出由内部传入无筛选条件
     * @param exportAll 是否由导出流程读取全员，普通统计请求不能开启
     * @return {@link SysAnnouncementStatsVO} 全体汇总和符合条件的人员
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysAnnouncementStatsVO collectStats(Long id, SysAnnouncementReaderQueryDTO queryDTO, boolean exportAll) {
        // 1. 校验公告归属，一次读取阅读记录并计算当前可见范围
        SysAnnouncement announcement = requireOwn(id);
        if (announcement.getMessageId() == null) {
            throw BizException.i18n("message.announcement.stats.unpublished");
        }
        Instant now = Instant.now();
        Map<Long, SysMessageDelivery> rows = sysMessageDeliveryRepository
            .findAnnouncementRows(announcement.getMessageId()).stream()
            .collect(Collectors.toMap(SysMessageDelivery::getUserId, Function.identity(),
                (left, _) -> left, LinkedHashMap::new));
        Set<Long> current = currentAudience(announcement, rows.keySet());
        Set<Long> userIds = new LinkedHashSet<>(current);
        userIds.addAll(rows.keySet());
        String keyword = StringUtils.trimToNull(queryDTO.getKeyword());
        Set<Long> keywordMatches = keyword == null ? Set.of() : new HashSet<>(sysUserRepository.findIdsByKeyword(keyword));

        // 2. 汇总始终统计当前应读人员，筛选只影响人员名单，不改变顶部汇总人数
        List<Long> matched = new ArrayList<>();
        int read = 0;
        int receipt = 0;
        int overdueCount = 0;
        for (Long userId : userIds) {
            SysMessageDelivery row = rows.get(userId);
            Instant readAt = row == null ? null : row.getReadAt();
            Instant receiptAt = row == null ? null : row.getReceiptAt();
            boolean isCurrent = current.contains(userId);
            boolean late = overdue(announcement, receiptAt, now);

            if (isCurrent) {
                read += readAt == null ? 0 : 1;
                receipt += receiptAt == null ? 0 : 1;
                overdueCount += late ? 1 : 0;
            }

            if (matchesReader(queryDTO, announcement.needsReceipt(), isCurrent, readAt, receiptAt, late)
                && (keyword == null || keywordMatches.contains(userId) || userId.toString().contains(keyword))) {
                matched.add(userId);
            }
        }

        // 3. 稳定排序后分页，只为选中的这一页补查姓名与账号
        matched.sort(Comparator.comparing((Long userId) -> !current.contains(userId)).thenComparing(Long::compareTo));
        long pageSize = exportAll ? Math.max(1, matched.size()) : Math.min(READER_PAGE_SIZE_MAX, queryDTO.normalizedPageSize());
        long pageNo = exportAll ? 1 : Math.clamp((matched.size() + pageSize - 1) / pageSize, 1, queryDTO.normalizedPageNo());
        List<Long> pageIds = matched.stream().skip((pageNo - 1) * pageSize).limit(pageSize).toList();

        Map<Long, SysUserVO> users = pageIds.isEmpty() ? Map.of() : sysUserRepository.findVOMapByIds(pageIds);
        List<SysAnnouncementStatsVO.Reader> readers = pageIds.stream().map(userId -> {
            SysMessageDelivery row = rows.get(userId);
            SysUserVO user = users.get(userId);
            Instant receiptAt = row == null ? null : row.getReceiptAt();
            return SysAnnouncementStatsVO.Reader.builder()
                .userId(userId)
                .userName(userName(user, userId))
                .account(user == null ? null : user.getAccount())
                .current(current.contains(userId))
                .readAt(row == null ? null : row.getReadAt())
                .receiptAt(receiptAt)
                .overdue(overdue(announcement, receiptAt, now))
                .build();
        }).toList();

        String remindSceneCode = SysNoticeMessageSceneProvider.ANNOUNCEMENT_REMIND.code();
        return SysAnnouncementStatsVO.builder()
            .audienceCount(current.size())
            .readCount(read)
            .receiptCount(receipt)
            .overdueCount(overdueCount)
            .lockedCount(announcement.isLockReceiver() ? rows.size() : null)
            .historyCount(userIds.size() - current.size())
            .lastRemindAt(sysMessageRepository.findLatestCreatedAt(remindSceneCode, id))
            .remindChannels(exportAll || !announcement.liveAt(now) ? List.of()
                : sysMessageSceneService.getRuntimeScene(remindSceneCode).usableChannels())
            .readers(RPage.of(pageNo, pageSize, matched.size(), readers))
            .build();
    }

    /**
     * 按当前范围、阅读和回执状态筛选；无回执要求的公告不参与回执状态筛选
     *
     * @param queryDTO     人员筛选条件
     * @param needsReceipt 公告是否要求回执
     * @param current      是否当前应读人员
     * @param readAt       阅读时间
     * @param receiptAt    回执时间
     * @param overdue      是否逾期
     * @return {@code boolean} 是否满足筛选
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static boolean matchesReader(SysAnnouncementReaderQueryDTO queryDTO, boolean needsReceipt, boolean current,
                                         Instant readAt, Instant receiptAt, boolean overdue) {
        return (queryDTO.getCurrent() == null || queryDTO.getCurrent() == current)
            && (queryDTO.getRead() == null || queryDTO.getRead() == (readAt != null))
            && (queryDTO.getReceipt() == null || (needsReceipt && queryDTO.getReceipt() == (receiptAt != null)))
            && (queryDTO.getOverdue() == null || queryDTO.getOverdue() == overdue);
    }

    /**
     * 导出阅读情况，UTF-8 带 BOM 的 CSV，表格软件可直接打开
     *
     * @param id 公告 ID
     * @return {@code byte[]} CSV 内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public byte[] exportStats(Long id) {
        // 1. 读取全部阅读记录，按当前语言生成 CSV 表头
        SysAnnouncementStatsVO stats = collectStats(id, new SysAnnouncementReaderQueryDTO(), true);
        StringBuilder csv = new StringBuilder(Utf8Utils.BOM);
        csv.append(CsvUtils.joinRow(List.of(
            I18nUtils.getMessage("message.announcement.export.user"),
            I18nUtils.getMessage("message.announcement.export.scope"),
            I18nUtils.getMessage("message.announcement.export.read-at"),
            I18nUtils.getMessage("message.announcement.export.receipt-at"),
            I18nUtils.getMessage("message.announcement.export.overdue")))).append(Chars.CRLF);

        // 2. 逐行写入阅读和回执状态，时间统一使用系统默认时区
        for (SysAnnouncementStatsVO.Reader reader : stats.readers().data()) {
            csv.append(CsvUtils.joinRow(Arrays.asList(
                    reader.userName(),
                    I18nUtils.getMessage(reader.current() ? "message.announcement.export.current"
                        : "message.announcement.export.history"),
                    reader.readAt(),
                    reader.receiptAt(),
                    reader.overdue() ? I18nUtils.getMessage("message.announcement.export.yes") : Chars.EMPTY)))
                .append(Chars.CRLF);
        }

        // 3. 记录导出操作，返回带 BOM 的 UTF-8 内容
        operationLog.export(id, null)
            .record("system.operation.announcement.export");
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 提醒未读：只提醒当前仍可见、尚未阅读或尚未回执的人；同一次提醒重复提交不会重复发送，两次提醒之间须间隔一段时间
     * 平台公告按人员所在租户分别生成提醒消息，租户用户在自己的工作区收到
     *
     * @param id        公告 ID
     * @param remindDTO 渠道和提醒标识
     * @return {@code int} 本次提醒人数，重复提交时为 0
     * @throws BizException 公告不在有效期、渠道不可用、间隔过短或没有需要提醒的人时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public int remind(Long id, SysAnnouncementRemindDTO remindDTO) {
        // 1. 公告仍在有效期内；同一次提醒重复提交直接返回，两次提醒须间隔一段时间
        SysAnnouncement announcement = requireOwn(id);
        Instant now = Instant.now();
        if (!announcement.liveAt(now)) {
            throw BizException.i18n("message.announcement.remind.offline");
        }
        String sceneCode = SysNoticeMessageSceneProvider.ANNOUNCEMENT_REMIND.code();
        String bizKey = "announcement:%d:remind:%s".formatted(id, remindDTO.requestId());
        if (sysMessageRepository.existsBySourceAndBizKey(sceneCode, id, bizKey)) {
            return 0;
        }
        Instant last = sysMessageRepository.findLatestCreatedAt(sceneCode, id);
        if (last != null && last.plus(REMIND_INTERVAL).isAfter(now)) {
            throw BizException.i18n("message.announcement.remind.too-frequent", REMIND_INTERVAL.toMinutes());
        }
        List<MessageChannel> channels = checkChannels(sceneCode, remindDTO.channels());

        // 2. 按工作区分组找出仍未阅读或未回执的人，锁定公告只提醒发布名单内的人
        Map<Long, SysMessageDelivery> rows = sysMessageDeliveryRepository.findAnnouncementRows(
                announcement.getMessageId()).stream()
            .collect(Collectors.toMap(SysMessageDelivery::getUserId, Function.identity(),
                (left, _) -> left, LinkedHashMap::new));
        Set<Long> locked = announcement.isLockReceiver() ? rows.keySet() : null;
        int total = 0;
        for (Map.Entry<Long, Set<Long>> group : audience(announcement).entrySet()) {
            List<Long> pending = group.getValue().stream()
                .filter(userId -> locked == null || locked.contains(userId))
                .filter(userId -> needsRemind(announcement, rows.get(userId)))
                .toList();
            if (pending.isEmpty()) {
                continue;
            }
            total += pending.size();

            // 3. 平台公告的租户成员在自己的工作区收到提醒
            Long workspaceTenantId = PLATFORM_KEY.equals(group.getKey()) ? null : group.getKey();
            UserContextHolder.runInWorkspace(workspaceTenantId, () -> sysMessageService.sendAnnouncement(
                SysNoticeMessageSceneProvider.ANNOUNCEMENT_REMIND, MessageSourceType.BUSINESS, announcement, bizKey,
                channels, pending));
        }
        if (total == 0) {
            throw BizException.i18n("message.announcement.remind.nobody");
        }
        operationLog.execute(id, announcement.getAnnouncementNo())
            .record("system.operation.announcement.remind");
        return total;
    }

    /**
     * 公告发布场景在当前工作区的配置，编辑页据此显示可选的通知渠道
     *
     * @return {@link SysMessageSceneVO} 发布场景
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysMessageSceneVO getPublishScene() {
        return sysMessageSceneService.getScene(SysNoticeMessageSceneProvider.ANNOUNCEMENT_PUBLISH.code());
    }

    /**
     * 平台公告可以投放的租户：正常可用的租户，按名称排序；租户工作区没有投放能力，返回空列表
     *
     * @return {@link List} 租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public List<SysAnnouncementTenantVO> listTargetTenants() {
        if (UserContextHolder.tenantId() != null) {
            return List.of();
        }
        List<Long> ids = sysTenantRepository.findUsableIds();
        if (ids.isEmpty()) {
            return List.of();
        }
        return sysTenantRepository.findUsableNameMapByIds(ids).entrySet().stream()
            .map(entry -> SysAnnouncementTenantVO.builder().id(entry.getKey()).name(entry.getValue()).build())
            .sorted(Comparator.comparing(SysAnnouncementTenantVO::name, Comparator.nullsLast(String::compareTo)))
            .toList();
    }

    // ---------------------------------------------------------------- 后台任务

    /**
     * 到点待发布的预约公告，后台任务逐条在所属工作区的身份下调用 {@link #publishScheduled(Long)}
     *
     * @return {@link List} 公告，只含 ID 和所属工作区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public List<SysAnnouncement> listDuePublish() {
        return sysAnnouncementRepository.findDuePublish(PUBLISH_BATCH);
    }

    /**
     * 把到达过期时间的公告标记为已过期；查看时另按过期时间判断，状态同步只影响管理列表
     *
     * @return {@code int} 更新条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public int updateExpired() {
        return sysAnnouncementRepository.updateExpired();
    }

    /**
     * 在公告所属工作区锁定并发布到期预约，避免重复生成消息
     * 已过期公告直接结束，回执截止已过时等待管理员修正
     *
     * @param id 公告 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public void publishScheduled(Long id) {
        SysAnnouncement announcement = sysAnnouncementRepository.findAnyById(id);
        Instant now = Instant.now();

        // 1. 已被处理、记过错误或还没到点的不发布
        if (announcement == null || announcement.getStatus() != AnnouncementStatus.SCHEDULED
            || announcement.getPublishError() != null || announcement.getScheduledAt().isAfter(now)) {
            return;
        }

        // 2. 已到过期时间的直接按条件结束；回执截止已过的报错，由后台任务记为发布失败
        int expectedVersion = announcement.getVersion();
        if (announcement.getExpireAt() != null && !announcement.getExpireAt().isAfter(now)) {
            VersionChecks.assertUpdated(sysAnnouncementRepository.updateExpiredById(
                announcement.getTenantId(), id, expectedVersion));
            return;
        }
        if (announcement.getReceiptDeadline() != null && !announcement.getReceiptDeadline().isAfter(now)) {
            throw BizException.i18n("message.announcement.receipt-deadline.passed");
        }

        // 3. 范围仍然有效才发布
        validateScope(announcement);
        publishNow(announcement, now, AnnouncementStatus.SCHEDULED, expectedVersion);
    }

    /**
     * 记录预约发布的配置问题，停止自动发布，等待管理员修正
     *
     * @param id    公告 ID
     * @param error 面向管理员的错误说明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public void updatePublishFailed(Long id, String error) {
        SysAnnouncement announcement = sysAnnouncementRepository.findAnyById(id);
        if (announcement == null || announcement.getStatus() != AnnouncementStatus.SCHEDULED) {
            return;
        }
        sysAnnouncementRepository.updatePublishError(
            announcement.getTenantId(), id, error, announcement.getVersion());
    }

    // ---------------------------------------------------------------- 个人

    /**
     * 分页查询我能看到的公告：置顶在前，再按发布时间倒序
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 公告，不含正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public RPage<SysAnnouncementBoardVO> pageBoard(SysAnnouncementBoardQueryDTO queryDTO) {
        Instant now = Instant.now();
        String title = StringUtils.trimToNull(queryDTO.getTitle());
        String section = StringUtils.trimToNull(queryDTO.getSectionCode());
        List<VisibleAnnouncement> visible = listVisible(now).stream()
            .filter(item -> title == null || Strings.CI.contains(item.announcement().getTitle(), title))
            .filter(item -> section == null || section.equals(item.announcement().getSectionCode()))
            .filter(item -> BooleanUtils.isNotTrue(queryDTO.getUnread()) || item.readAt() == null)
            .sorted(Comparator.comparing((VisibleAnnouncement item) -> !item.announcement().toppedAt(now))
                .thenComparing(item -> item.announcement().getPublishedAt(), Comparator.reverseOrder())
                .thenComparing(item -> item.announcement().getId(), Comparator.reverseOrder()))
            .toList();
        int size = Math.max(1, queryDTO.getPageSize());
        int pageNo = Math.max(1, queryDTO.getPageNo());
        List<SysAnnouncementBoardVO> data = visible.stream().skip((long) (pageNo - 1) * size).limit(size)
            .map(item -> toBoardVO(item, now, false)).toList();
        return RPage.of(pageNo, size, visible.size(), data);
    }

    /**
     * 打开一条公告：成功返回详情后记为已读，必读公告不能通过列表或“全部已读”代替打开
     *
     * @param id 公告 ID
     * @return {@link SysAnnouncementBoardVO} 详情，含正文和附件
     * @throws BizException 公告不可见、已过期或已撤回时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public SysAnnouncementBoardVO getBoard(Long id) {
        // 1. 确认公告当前可见，再读取个人阅读状态
        Instant now = Instant.now();
        VisibleAnnouncement item = requireVisible(id, now);
        SysAnnouncement announcement = item.announcement();
        Long userId = UserContextHolder.require().userId();
        Instant readAt = item.readAt();

        // 2. 首次打开时补建个人记录并标为已读，随后通知其他会话刷新
        if (readAt == null) {
            sysMessageDeliveryRepository.saveAnnouncementRow(
                announcement.getTenantId(), announcement.getMessageId(), userId);
            sysMessageDeliveryRepository.updateAnnouncementRead(List.of(announcement.getMessageId()), userId, now);
            readAt = now;
            notifySelf(userId);
        }

        return toBoardVO(new VisibleAnnouncement(announcement, readAt, item.receiptAt()), now, true);
    }

    /**
     * 提交回执“已阅读并知悉”，同时补记已读；截止后仍可补回执，公告过期或撤回后不再接收
     *
     * @param id 公告 ID
     * @throws BizException 公告不需要回执、不可见、已过期或已撤回时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public void receipt(Long id) {
        // 1. 确认公告可见且要求回执，已回执时不重复写入
        Instant now = Instant.now();
        VisibleAnnouncement item = requireVisible(id, now);
        SysAnnouncement announcement = item.announcement();
        if (!announcement.needsReceipt()) {
            throw BizException.i18n("message.announcement.receipt.not-required");
        }
        if (item.receiptAt() != null) {
            return;
        }

        // 2. 补建个人记录并写入首次回执时间，同时补记已读
        Long userId = UserContextHolder.require().userId();
        sysMessageDeliveryRepository.saveAnnouncementRow(
            announcement.getTenantId(), announcement.getMessageId(), userId);
        sysMessageDeliveryRepository.updateAnnouncementReceipt(announcement.getMessageId(), userId, now);
        notifySelf(userId);
    }

    /**
     * 全部已读：只处理阅读要求为“无”的公告，普通公告补建个人记录，锁定公告更新原记录；
     * 必读和需回执的公告保留未读，直到打开详情
     *
     * @return {@code int} 本次标记的条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @BizTransactional
    public int updateAllRead() {
        // 1. 只选当前可见且无需逐条打开的未读公告
        Instant now = Instant.now();
        Long userId = UserContextHolder.require().userId();
        List<SysAnnouncement> targets = listVisible(now).stream()
            .filter(item -> item.readAt() == null && !item.announcement().mustRead())
            .map(VisibleAnnouncement::announcement)
            .toList();
        if (targets.isEmpty()) {
            return 0;
        }

        // 2. 批量补建个人记录并标记已读，再提示本人其他会话刷新
        sysMessageDeliveryRepository.saveAnnouncementRows(targets.stream()
            .map(announcement -> lockedRow(announcement.getTenantId(), announcement.getMessageId(), userId))
            .toList());
        int count = sysMessageDeliveryRepository.updateAnnouncementRead(
            targets.stream().map(SysAnnouncement::getMessageId).toList(), userId, now);
        notifySelf(userId);
        return count;
    }

    /**
     * 返回当前用户可见公告的未读数、弹窗和横幅，共用一次可见范围计算
     * 弹窗按紧急程度和发布时间倒序，包含未读的必读或弹窗公告，以及未回执公告
     *
     * @return {@link SysAnnouncementNoticeVO} 公告提醒，列表不含正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysAnnouncementNoticeVO getNotice() {
        Instant now = Instant.now();
        List<VisibleAnnouncement> visible = listVisible(now);
        long unread = visible.stream().filter(item -> item.readAt() == null).count();
        List<SysAnnouncementBoardVO> popups = visible.stream()
            .filter(item -> {
                SysAnnouncement announcement = item.announcement();
                boolean unreadPopup = item.readAt() == null && (announcement.mustRead()
                    || announcement.getDisplayModes().contains(AnnouncementDisplayMode.POPUP));
                boolean receiptPending = announcement.needsReceipt() && item.receiptAt() == null;
                return unreadPopup || receiptPending;
            })
            .sorted(Comparator.comparing((VisibleAnnouncement item) -> item.announcement().getUrgency()).reversed()
                .thenComparing(item -> item.announcement().getPublishedAt(), Comparator.reverseOrder()))
            .map(item -> toBoardVO(item, now, false))
            .toList();
        List<SysAnnouncementBoardVO> banners = visible.stream()
            .filter(item -> item.announcement().getDisplayModes().contains(AnnouncementDisplayMode.BANNER))
            .map(item -> toBoardVO(item, now, false))
            .toList();
        return SysAnnouncementNoticeVO.builder().unread(unread).popups(popups).banners(banners).build();
    }

    /**
     * 读取我能看到的公告的附件：先检查公告可见和有效期，再核对文件位于附件清单中且属于公告所在工作区
     *
     * @param id     公告 ID
     * @param fileId 文件 ID
     * @return {@link FileContentDTO} 原件流，由调用方关闭
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public FileContentDTO getBoardAttachmentContent(Long id, Long fileId) {
        return openAttachment(requireVisible(id, Instant.now()).announcement(), fileId);
    }

    /**
     * 后台发送公告相关邮件、短信前的检查：公告仍在有效期内才发送；不检查单个接收人的范围变化
     *
     * @param announcementId 公告 ID
     * @return {@code boolean} 公告仍有效时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public boolean isLive(Long announcementId) {
        SysAnnouncement announcement = sysAnnouncementRepository.findAnyById(announcementId);
        return announcement != null && announcement.liveAt(Instant.now());
    }

    // ---------------------------------------------------------------- 发布

    /**
     * 立即发布，须在公告所属工作区的身份下调用，按来源状态和预期版本条件更新
     *
     * @param announcement    公告
     * @param now             发布时间
     * @param expectedStatus  预期来源状态（草稿或预约）
     * @param expectedVersion 预期乐观锁版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void publishNow(SysAnnouncement announcement, Instant now,
                            AnnouncementStatus expectedStatus, int expectedVersion) {
        // 1. 生成编号，算出当前可见人员
        announcement.setAnnouncementNo(sysCodeRuleApi.next(CodeRules.SYSTEM_ANNOUNCEMENT));
        Map<Long, Set<Long>> audience = audience(announcement);
        Set<Long> userIds = new LinkedHashSet<>();
        audience.values().forEach(userIds::addAll);

        // 2. 写入发布消息；锁定公告同时写下发布名单
        announcement.setPublishedAt(now);
        Long messageId = sysMessageService.sendAnnouncement(SysNoticeMessageSceneProvider.ANNOUNCEMENT_PUBLISH,
            MessageSourceType.ANNOUNCEMENT, announcement, "announcement:%d:publish".formatted(announcement.getId()),
            announcement.getNotifyChannels(), userIds);
        if (announcement.isLockReceiver()) {
            sysMessageDeliveryRepository.saveAll(userIds.stream()
                .map(userId -> lockedRow(announcement.getTenantId(), messageId, userId)).toList());
        }

        // 3. 按来源状态与版本条件标记已发布，失败整事务回滚；成功后提醒可见人员刷新
        announcement.setMessageId(messageId);
        announcement.setStatus(AnnouncementStatus.PUBLISHED);
        announcement.setPublishError(null);
        VersionChecks.assertUpdated(sysAnnouncementRepository.updatePublished(announcement, expectedStatus, expectedVersion));
        notifyChanged(audience);
        operationLog.execute(announcement.getId(), announcement.getAnnouncementNo())
            .record("system.operation.announcement.publish");
    }

    /**
     * 锁定公告的发布名单行：发布消息的站内行，不代表已读，也不计入发送成功数
     *
     * @param tenantId  发布消息所属工作区
     * @param messageId 发布消息 ID
     * @param userId    用户 ID
     * @return {@link SysMessageDelivery} 名单行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static SysMessageDelivery lockedRow(Long tenantId, Long messageId, Long userId) {
        SysMessageDelivery row = SysMessageDelivery.of(tenantId, messageId, MessageSourceType.ANNOUNCEMENT, MessageChannel.IN_APP);
        row.setReceiverType(MessageReceiverType.USER);
        row.setUserId(userId);
        row.setReceiverKey(SysMessageDelivery.userKey(userId));
        row.setStatus(MessageDeliveryStatus.SUCCEEDED);
        return row;
    }

    // ---------------------------------------------------------------- 可见范围

    /**
     * 按工作区分组的当前可见人员：本工作区公告只有一组；平台公告包含平台工作区的范围，以及每个投放租户的成员或管理员
     * 同一用户只归入第一个分组，平台公告的阅读和提醒不按租户重复
     *
     * @param announcement 公告
     * @return {@link Map} 工作区键到用户，平台为 {@link #PLATFORM_KEY}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private Map<Long, Set<Long>> audience(SysAnnouncement announcement) {
        Map<Long, Set<Long>> groups = new LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        if (!announcement.platform()) {
            Long tenantId = announcement.getTenantId();
            groups.put(tenantId, new LinkedHashSet<>(members(workspaceAudience(announcement, tenantId, List::of), tenantId)));
            return groups;
        }
        addGroup(groups, seen, PLATFORM_KEY, members(workspaceAudience(announcement, null, List::of), null));
        // 投放租户只查一次，逐个租户展开时不再重复查询
        List<Long> targetTenantIds = targetTenants(announcement);
        for (Long tenantId : targetTenantIds) {
            addGroup(groups, seen, tenantId, members(workspaceAudience(announcement, tenantId, () -> targetTenantIds), tenantId));
        }
        return groups;
    }

    /**
     * 把一组用户中尚未出现过的加入分组
     *
     * @param groups 分组
     * @param seen   已出现的用户
     * @param key    工作区键
     * @param users  该工作区可见的用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static void addGroup(Map<Long, Set<Long>> groups, Set<Long> seen, Long key, Collection<Long> users) {
        Set<Long> fresh = users.stream().filter(seen::add).collect(Collectors.toCollection(LinkedHashSet::new));
        if (fresh.isEmpty()) {
            return;
        }

        groups.put(key, fresh);
    }

    /**
     * 当前应读人员：所有工作区可见人员的并集；锁定公告再与发布名单取交集
     *
     * @param announcement 公告
     * @param lockedUsers  发布名单
     * @return {@link Set} 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private Set<Long> currentAudience(SysAnnouncement announcement, Set<Long> lockedUsers) {
        Set<Long> users = new LinkedHashSet<>();
        audience(announcement).values().forEach(users::addAll);
        if (announcement.isLockReceiver()) {
            users.retainAll(lockedUsers);
        }
        return users;
    }

    /**
     * 公告在一个工作区中当前的可见范围，短时缓存
     * 公告所属工作区按发布范围计算；租户查看平台公告时，按面向人员取全部成员或租户管理员
     *
     * @param announcement    公告
     * @param tenantId        工作区，平台为空
     * @param targetTenantIds 平台公告的投放租户，只在缓存未命中且查看的是其他租户时读取
     * @return {@link AnnouncementAudience} 可见范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private AnnouncementAudience workspaceAudience(SysAnnouncement announcement, Long tenantId,
                                                   Supplier<List<Long>> targetTenantIds) {
        String key = "%d:%s".formatted(announcement.getId(), UserContext.Session.scope(tenantId, Chars.COLON));
        return audienceCache.get(key, ignored -> UserContextHolder.callInWorkspace(tenantId, () -> Objects.equals(tenantId, announcement.getTenantId())
            ? scopeAudience(announcement.getReceiverScope(), tenantId)
            : targetAudience(announcement, tenantId, targetTenantIds.get())));
    }

    /**
     * 把可见范围展开成具体用户；面向全体成员时才读取工作区全部有效成员，再去掉排除名单
     *
     * @param audience 可见范围
     * @param tenantId 工作区，平台为空
     * @return {@link Collection} 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private Collection<Long> members(AnnouncementAudience audience, Long tenantId) {
        if (!audience.everyone()) {
            return audience.userIds();
        }
        return UserContextHolder.callInWorkspace(tenantId, () -> sysUserRepository.findActiveWorkspaceMembers(tenantId))
            .stream()
            .map(SysUserContextVO.LeaderCandidate::getId)
            .filter(userId -> !audience.userIds().contains(userId))
            .toList();
    }

    /**
     * 按发布范围计算工作区内的可见范围；“全体成员”记为全部有效成员减去排除规则命中的人，不在这里展开成员
     *
     * @param rules    发布范围
     * @param tenantId 工作区，平台为空
     * @return {@link AnnouncementAudience} 可见范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private AnnouncementAudience scopeAudience(List<MessageReceiverRule> rules, Long tenantId) {
        if (rules.isEmpty() || rules.stream().anyMatch(rule -> rule.type() == ReceiverRuleType.ALL && rule.excluded())) {
            return AnnouncementAudience.NOBODY;
        }

        boolean everyone = rules.stream().anyMatch(rule -> rule.type() == ReceiverRuleType.ALL);
        List<MessageReceiverRule> others = rules.stream().filter(rule -> rule.type() != ReceiverRuleType.ALL).toList();

        // 未包含全员时，按普通包含和排除规则计算人员
        if (!everyone) {
            return AnnouncementAudience.only(listRuleUsers(others, tenantId));
        }

        // 包含全员时只计算排除名单，避免在此读取工作区全部成员
        List<MessageReceiverRule> excluded = others.stream().filter(MessageReceiverRule::excluded)
            .map(rule -> MessageReceiverRule.ofIds(ReceiverRuleMode.INCLUDE, rule.type(), rule.ids(), rule.includeChild()))
            .toList();
        return AnnouncementAudience.everyoneExcept(excluded.isEmpty() ? List.of() : listRuleUsers(excluded, tenantId));
    }

    /**
     * 用消息中心的接收人规则计算固定对象命中的有效成员
     *
     * @param rules    规则，不含全体成员
     * @param tenantId 工作区，平台为空
     * @return {@link List} 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private List<Long> listRuleUsers(List<MessageReceiverRule> rules, Long tenantId) {
        if (rules.stream().allMatch(MessageReceiverRule::excluded)) {
            return List.of();
        }
        MessageReceiverContextDTO context = MessageReceiverContextDTO.builder()
            .sceneCode(SysNoticeMessageSceneProvider.ANNOUNCEMENT_PUBLISH.code())
            .tenantId(tenantId)
            .build();
        return sysMessageSceneService.listReceivers(SysNoticeMessageSceneProvider.ANNOUNCEMENT_PUBLISH, rules, context,
            Map.of(), List.of(), List.of()).userIds();
    }

    /**
     * 平台公告在一个租户中面向的人员：全部有效成员，或其中的租户管理员
     *
     * @param announcement    平台公告
     * @param tenantId        租户
     * @param targetTenantIds 平台公告的投放租户
     * @return {@link AnnouncementAudience} 可见范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private AnnouncementAudience targetAudience(SysAnnouncement announcement, Long tenantId, Collection<Long> targetTenantIds) {
        if (tenantId == null || !targetTenantIds.contains(tenantId)) {
            return AnnouncementAudience.NOBODY;
        }
        if (announcement.getTargetMemberType() == AnnouncementTargetMemberType.TENANT_ADMINS) {
            Long roleId = sysRoleRepository.findEnabledIdByTenantIdAndCode(tenantId, RoleCode.TENANT_ADMIN.getCode());
            if (roleId == null) {
                return AnnouncementAudience.NOBODY;
            }
            Set<Long> admins = sysRoleRepository.findAllocatedUserIdsByRoleIds(List.of(roleId));
            return admins.isEmpty() ? AnnouncementAudience.NOBODY
                : AnnouncementAudience.only(sysUserRepository.findActiveWorkspaceMemberIds(tenantId, admins));
        }
        return AnnouncementAudience.everyoneExcept(List.of());
    }

    /**
     * 平台公告投放的可用租户
     *
     * @param announcement 平台公告
     * @return {@link List} 租户 ID，没有投放时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private List<Long> targetTenants(SysAnnouncement announcement) {
        if (announcement.getTargetTenantMode() == null) {
            return List.of();
        }
        List<Long> usable = sysTenantRepository.findUsableIds();
        if (announcement.getTargetTenantMode() == AnnouncementTargetTenantMode.ALL) {
            return usable;
        }
        Set<Long> specified = new HashSet<>(Objects.requireNonNullElse(announcement.getTargetTenantIds(), List.of()));
        return usable.stream().filter(specified::contains).toList();
    }

    /**
     * 当前用户在当前工作区能看到的有效公告，附带本人的阅读和回执时间
     *
     * @param now 当前时间
     * @return {@link List} 可见公告
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private List<VisibleAnnouncement> listVisible(Instant now) {
        Long tenantId = UserContextHolder.tenantId();
        return filterVisible(tenantId, sysAnnouncementRepository.findLiveInWorkspace(tenantId, now));
    }

    /**
     * 从工作区内的有效公告中筛出当前用户能看到的，附带本人的阅读和回执时间
     *
     * @param tenantId   当前工作区，平台为空
     * @param candidates 工作区内的有效公告
     * @return {@link List} 可见公告，保持候选顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private List<VisibleAnnouncement> filterVisible(Long tenantId, List<SysAnnouncement> candidates) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        Long userId = UserContextHolder.require().userId();
        Map<Long, SysMessageDelivery> rows = sysMessageDeliveryRepository.findAnnouncementRows(
                candidates.stream().map(SysAnnouncement::getMessageId).filter(Objects::nonNull).toList(), userId)
            .stream()
            .collect(Collectors.toMap(SysMessageDelivery::getMessageId, Function.identity(), (left, _) -> left));
        // 锁定公告只对发布名单内的人可见，名单外的不再计算范围
        // 面向全体成员的公告只需确认本人仍是有效成员，整个请求最多查一次
        Supplier<Boolean> activeMember = Suppliers.memoize(() ->
            sysUserRepository.findActiveWorkspaceMemberIds(tenantId, List.of(userId)).contains(userId));
        return candidates.stream()
            .filter(announcement -> !announcement.isLockReceiver() || rows.containsKey(announcement.getMessageId()))
            .filter(announcement -> workspaceAudience(announcement, tenantId, () -> targetTenants(announcement))
                .contains(userId, activeMember))
            .map(announcement -> {
                SysMessageDelivery row = rows.get(announcement.getMessageId());
                return new VisibleAnnouncement(announcement, row == null ? null : row.getReadAt(), row == null ? null : row.getReceiptAt());
            })
            .toList();
    }

    /**
     * 当前用户能看到的一条有效公告
     *
     * @param id  公告 ID
     * @param now 当前时间
     * @return {@link VisibleAnnouncement} 公告及本人状态
     * @throws BizException 不可见、已过期或已撤回时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private VisibleAnnouncement requireVisible(Long id, Instant now) {
        Long tenantId = UserContextHolder.tenantId();
        SysAnnouncement announcement = sysAnnouncementRepository.findLiveInWorkspaceById(tenantId, id, now);
        return filterVisible(tenantId, Stream.ofNullable(announcement).toList()).stream().findFirst()
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "message.announcement.unavailable"));
    }

    // ---------------------------------------------------------------- 校验与转换

    /**
     * 写入内容类字段：标题、摘要、栏目、紧急程度、发布部门、正文、附件、展示方式、置顶和过期时间
     *
     * @param announcement 公告
     * @param dto          请求
     * @throws BizException 正文、附件或发布部门不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void applyContent(SysAnnouncement announcement, SysAnnouncementSaveDTO dto) {
        // 1. 正文清洗后不能为空且不超长；摘要为空时从正文截取
        Long tenantId = announcement.getTenantId();
        String content = messageHtmlSanitizer.sanitize(dto.content());
        String plain = MessageHtmlSanitizer.toPlainText(content);
        if (plain.isEmpty() && !content.contains("<img")) {
            throw BizException.i18n("message.announcement.content.empty");
        }
        if (MessageContentPolicy.length(content) > MessageContentPolicy.EMAIL_BODY_MAX) {
            throw BizException.i18n("message.announcement.content.too-long", MessageContentPolicy.EMAIL_BODY_MAX);
        }
        announcement.setTitle(StringUtils.trim(dto.title()));
        String summary = StringUtils.trimToNull(dto.summary());
        announcement.setSummary(StringUtils.defaultIfEmpty(summary,
            StringUtils.trimToNull(MessageContentPolicy.truncate(plain, AUTO_SUMMARY_MAX))));
        announcement.setSectionCode(StringUtils.trimToNull(dto.sectionCode()));
        announcement.setUrgency(dto.urgency());
        announcement.setContent(content);

        // 2. 发布部门须是当前工作区启用的部门，没填名称时取部门名称
        String deptName = StringUtils.trimToNull(dto.publishDeptName());
        if (dto.publishDeptId() != null) {
            if (sysDeptRepository.findEnabledIdsByWorkspace(tenantId, List.of(dto.publishDeptId())).isEmpty()) {
                throw BizException.i18n("message.announcement.dept.invalid");
            }
            if (deptName == null) {
                deptName = sysDeptRepository.findNameMapByIds(tenantId, List.of(dto.publishDeptId()))
                    .get(dto.publishDeptId());
            }
        }
        announcement.setPublishDeptId(dto.publishDeptId());
        announcement.setPublishDeptName(deptName);

        // 3. 附件去重后不超过上限，且都属于当前工作区、仍可读取
        List<Long> fileIds = dto.attachmentFileIds() == null ? List.of()
            : dto.attachmentFileIds().stream().filter(Objects::nonNull).distinct().toList();
        if (fileIds.size() > ATTACHMENT_MAX) {
            throw BizException.i18n("message.announcement.attachment.too-many", ATTACHMENT_MAX);
        }
        Set<Long> readable = sysFileService.getInternalFileMap(fileIds, tenantId).keySet();
        fileIds.stream().filter(fileId -> !readable.contains(fileId)).findFirst().ifPresent(fileId -> {
            throw BizException.i18n("message.attachment.unavailable", fileId);
        });
        announcement.setAttachmentFileIds(fileIds);

        // 4. 公告栏始终展示，置顶只在勾选时保留到期时间
        Set<AnnouncementDisplayMode> modes = EnumSet.of(AnnouncementDisplayMode.BOARD);
        if (dto.displayModes() != null) {
            dto.displayModes().stream().filter(Objects::nonNull).forEach(modes::add);
        }
        announcement.setDisplayModes(List.copyOf(modes));
        boolean top = BooleanUtils.isTrue(dto.topFlag());
        announcement.setTop(top);
        announcement.setTopUntil(top ? dto.topUntil() : null);
        announcement.setExpireAt(dto.expireAt());
    }

    /**
     * 写入发布前可以修改的字段：发布范围、锁定接收人、平台投放、阅读要求、回执截止、发布提醒和定时发布时间
     *
     * @param announcement 公告
     * @param dto          请求
     * @throws BizException 范围、投放或提醒渠道不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void applyScope(SysAnnouncement announcement, SysAnnouncementSaveDTO dto) {
        // 1. 发布范围逐条校验类型和引用数量，报错时带上规则序号
        List<SysAnnouncementSaveDTO.Scope> scope = Objects.requireNonNullElse(dto.receiverScope(), List.of());
        if (scope.size() > MessageReceiverRule.MAX_RULES) {
            throw BizException.i18n("message.scene.rules.too-many", MessageReceiverRule.MAX_RULES);
        }
        List<MessageReceiverRule> rules = new ArrayList<>();
        for (int index = 0; index < scope.size(); index++) {
            SysAnnouncementSaveDTO.Scope item = scope.get(index);
            int position = index + 1;
            if (item.type() == null || !item.type().allowedInAnnouncement()) {
                throw BizException.i18n("message.announcement.scope.type-invalid", position);
            }
            MessageReceiverRule rule = MessageReceiverRule.ofIds(item.mode(), item.type(), item.ids(), item.includeChild())
                .normalized();
            if (rule.type().referencesIds() && (rule.ids().isEmpty() || rule.ids().size() > MessageReceiverRule.MAX_IDS)) {
                throw BizException.i18n("message.rule.ids.empty", position);
            }
            rules.add(rule);
        }
        announcement.setReceiverScope(rules);
        announcement.setLockReceiver(BooleanUtils.isTrue(dto.lockReceiverFlag()));

        // 2. 投放租户只有平台公告能设置
        if (announcement.platform()) {
            List<Long> tenantIds = null;
            if (dto.targetTenantMode() == AnnouncementTargetTenantMode.SPECIFIED) {
                tenantIds = dto.targetTenantIds() == null ? List.of() : dto.targetTenantIds().stream().distinct().toList();
            }
            announcement.setTargetTenantMode(dto.targetTenantMode());
            announcement.setTargetTenantIds(tenantIds);
            announcement.setTargetMemberType(dto.targetTenantMode() == null ? null
                : Objects.requireNonNullElse(dto.targetMemberType(), AnnouncementTargetMemberType.ALL_MEMBERS));
        } else if (dto.targetTenantMode() != null || dto.targetMemberType() != null
            || ObjectUtils.isNotEmpty(dto.targetTenantIds())) {
            throw BizException.i18n("message.announcement.target.platform-only");
        }

        // 3. 阅读要求、回执截止、定时发布和发布提醒渠道，最后整体检查范围
        announcement.setReadRequirement(dto.readRequirement());
        announcement.setReceiptDeadline(dto.receiptDeadline());
        announcement.setScheduledAt(dto.scheduledAt());
        List<MessageChannel> channels = dto.notifyChannels() == null ? List.of(MessageChannel.IN_APP)
            : dto.notifyChannels().stream().filter(Objects::nonNull).distinct().toList();
        announcement.setNotifyChannels(checkChannels(SysNoticeMessageSceneProvider.ANNOUNCEMENT_PUBLISH.code(), channels));
        validateScope(announcement);
    }

    /**
     * 检查发布范围和平台投放：至少有一个对象，引用仍有效，指定的租户可用
     *
     * @param announcement 公告
     * @throws BizException 范围为空、引用失效或租户不可用时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void validateScope(SysAnnouncement announcement) {
        boolean hasRules = announcement.getReceiverScope().stream().anyMatch(rule -> !rule.excluded());
        if (!hasRules && announcement.getTargetTenantMode() == null) {
            throw BizException.i18n("message.announcement.scope.empty");
        }
        sysMessageSceneService.checkRuleReferences(announcement.getReceiverScope());
        if (announcement.getTargetTenantMode() == AnnouncementTargetTenantMode.SPECIFIED) {
            List<Long> ids = announcement.getTargetTenantIds();
            if (ObjectUtils.isEmpty(ids)) {
                throw BizException.i18n("message.announcement.target.tenants-empty");
            }
            if (sysTenantRepository.findUsableNameMapByIds(ids).size() != ids.size()) {
                throw BizException.i18n("message.announcement.target.tenants-invalid");
            }
        }
    }


    /**
     * 渠道须是场景在平台和当前工作区都已开放的渠道
     *
     * @param sceneCode 场景编码
     * @param channels  选择的渠道
     * @return {@link List} 去重后的渠道
     * @throws BizException 有渠道未开放时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private List<MessageChannel> checkChannels(String sceneCode, List<MessageChannel> channels) {
        if (channels.isEmpty()) {
            return List.of();
        }
        SysMessageSceneService.checkUsableChannels(sysMessageSceneService.getRuntimeScene(sceneCode), channels);
        return channels.stream().distinct().toList();
    }

    /**
     * 当前工作区自己的公告
     *
     * @param id 公告 ID
     * @return {@link SysAnnouncement} 公告
     * @throws BizException 不存在时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysAnnouncement requireOwn(Long id) {
        SysAnnouncement announcement = sysAnnouncementRepository.findById(UserContextHolder.tenantId(), id);
        if (announcement == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.announcement.not-found");
        }
        return announcement;
    }

    /**
     * 打开公告附件：文件须在附件清单中，且属于公告所在工作区
     *
     * @param announcement 公告
     * @param fileId       文件 ID
     * @return {@link FileContentDTO} 原件流，由调用方关闭
     * @throws BizException 文件不在清单中或已不可读取时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private FileContentDTO openAttachment(SysAnnouncement announcement, Long fileId) {
        SysFile file = announcement.getAttachmentFileIds().contains(fileId)
            ? sysFileService.getInternalFile(fileId, announcement.getTenantId()) : null;
        if (file == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.attachment.unavailable", fileId);
        }
        return sysFileService.openInternal(file);
    }

    /**
     * 附件明细，文件一次查出；已不可读取的仍按原顺序列出并标记
     *
     * @param tenantId 公告所在工作区
     * @param fileIds  附件文件 ID
     * @return {@link List} 附件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private List<SysAnnouncementAttachmentVO> attachments(Long tenantId, List<Long> fileIds) {
        Map<Long, SysFile> files = sysFileService.getInternalFileMap(fileIds, tenantId);
        return fileIds.stream().map(fileId -> sysAnnouncementAssembler.toAttachmentVO(fileId, files.get(fileId)))
            .toList();
    }

    /**
     * 转换个人公告视图
     *
     * @param item   公告及本人状态
     * @param now    当前时间
     * @param detail 是否返回正文和附件
     * @return {@link SysAnnouncementBoardVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private SysAnnouncementBoardVO toBoardVO(VisibleAnnouncement item, Instant now, boolean detail) {
        SysAnnouncement announcement = item.announcement();
        boolean topped = announcement.toppedAt(now);
        boolean platform = announcement.platform() && UserContextHolder.tenantId() != null;
        return detail
            ? sysAnnouncementAssembler.toBoardDetailVO(announcement, item.readAt(), item.receiptAt(), topped, platform,
            attachments(announcement.getTenantId(), announcement.getAttachmentFileIds()))
            : sysAnnouncementAssembler.toBoardVO(announcement, item.readAt(), item.receiptAt(), topped, platform);
    }

    /**
     * 提示这些用户的在线会话刷新公告和未读数
     *
     * @param audience 按工作区分组的用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void notifyChanged(Map<Long, Set<Long>> audience) {
        audience.forEach((key, users) -> {
            if (users.isEmpty()) {
                return;
            }

            eventPublisher.publishEvent(MessageInboxChangedEvent.builder()
                .tenantId(PLATFORM_KEY.equals(key) ? null : key)
                .userIds(users)
                .kind(MessageInboxKind.ANNOUNCEMENT)
                .build());
        });
    }

    /**
     * 提示本人的其他会话刷新未读数
     *
     * @param userId 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void notifySelf(Long userId) {
        eventPublisher.publishEvent(MessageInboxChangedEvent.builder()
            .tenantId(UserContextHolder.tenantId())
            .userIds(Set.of(userId))
            .kind(MessageInboxKind.ANNOUNCEMENT)
            .build());
    }

    /**
     * 是否需要提醒：尚未阅读，或需要回执但尚未回执
     *
     * @param announcement 公告
     * @param row          个人记录，可为空
     * @return {@code boolean} 需要提醒时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static boolean needsRemind(SysAnnouncement announcement, SysMessageDelivery row) {
        if (row == null || row.getReadAt() == null) {
            return true;
        }
        return announcement.needsReceipt() && row.getReceiptAt() == null;
    }

    /**
     * 回执是否逾期：有统一截止时，截止后才回执，或截止后仍未回执
     *
     * @param announcement 公告
     * @param receiptAt    回执时间
     * @param now          当前时间
     * @return {@code boolean} 逾期时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static boolean overdue(SysAnnouncement announcement, Instant receiptAt, Instant now) {
        Instant deadline = announcement.getReceiptDeadline();
        if (deadline == null) {
            return false;
        }
        return receiptAt == null ? now.isAfter(deadline) : receiptAt.isAfter(deadline);
    }

    /**
     * 用户显示名称，用户已删除时显示 ID
     *
     * @param user   用户
     * @param userId 用户 ID
     * @return {@link String} 名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static String userName(SysUserVO user, Long userId) {
        if (user == null) {
            return String.valueOf(userId);
        }
        return StringUtils.defaultIfBlank(user.getRealName(), user.getAccount());
    }
}
