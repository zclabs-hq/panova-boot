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

package cn.zclabs.panova.modules.system.infrastructure.schedule;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.PanovaJob;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.service.SysSettingRuntimeService;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.PasswordSetting;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAuthMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 每日向密码临期用户的各有效工作区发送站内提醒，邮件仅随第一条发送
 * 按用户与到期日去重，到期计算与 {@link PasswordSetting#expiryOf} 共用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PasswordExpiryRemindJob {

    /**
     * 任务名称，用于审计
     */
    private static final String JOB_NAME = "password-expiry-remind";

    private final SysSettingRuntimeService sysSettingRuntimeService;

    private final SysTenantRepository sysTenantRepository;
    private final SysUserRepository sysUserRepository;

    private final SysMessageApi sysMessageApi;

    /**
     * 由任务执行器扫描并调用
     * 提醒密码即将到期的用户；单个用户失败不影响其他用户，任务以平台身份执行并自带 traceId
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @SuppressWarnings("unused")
    @PanovaJob("panovaPasswordExpiryRemind")
    public void remindOnSchedule() {
        PanovaJobContext.log("密码到期提醒开始");
        BackgroundIdentity.runAsPlatform(JOB_NAME, this::remindExpiringUsers);
    }

    /**
     * 查出进入提醒窗口的用户，在其所属的每个工作区发送提醒；单个失败只记告警，结束后向调度中心报告失败数
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    private void remindExpiringUsers() {
        // 1. 有效期为 0 表示永不过期，没有提醒窗口
        PasswordSetting policy = sysSettingRuntimeService.getPasswordPolicy();
        if (policy.expireDays() == 0) {
            PanovaJobContext.log("密码到期提醒完成: 密码永不过期，无需提醒");
            return;
        }

        // 2. 以平台身份一次查出进入窗口的全部启用用户，窗口起点与登录时的临期判定一致
        Instant now = Instant.now();
        List<SysUser> users = sysUserRepository.findPasswordExpiringUsers(policy.remindAnchorBefore(now));
        if (users.isEmpty()) {
            PanovaJobContext.log("密码到期提醒完成: 无待提醒用户");
            return;
        }

        // 3. 逐个工作区筛出有效成员后在该工作区内发送，邮件只随同一用户的第一条发送
        List<Long> userIds = users.stream().map(SysUser::getId).toList();
        Map<Long, SysUser> usersById = users.stream().collect(Collectors.toMap(SysUser::getId, Function.identity()));
        List<Long> workspaces = new ArrayList<>();
        workspaces.add(null);
        workspaces.addAll(sysTenantRepository.findUsableIds());
        Set<Long> emailed = new HashSet<>();
        int sent = 0;
        int failures = 0;
        for (Long tenantId : workspaces) {
            for (Long userId : sysUserRepository.findActiveWorkspaceMemberIds(tenantId, userIds)) {
                MessageSendCommandDTO command = remindCommand(policy, usersById.get(userId), now, !emailed.contains(userId));
                try {
                    BackgroundIdentity.runInWorkspace(JOB_NAME, tenantId, () -> sysMessageApi.send(command));
                    emailed.add(userId);
                    sent++;
                } catch (RuntimeException ex) {
                    // 4. 单个用户失败只记告警，继续处理本轮其他用户
                    log.warn("密码到期提醒发送失败: userId={}, tenantId={}", userId, tenantId, ex);
                    failures++;
                }
            }
        }
        log.info("密码到期提醒完成, 命中={}, 发送={}, 失败={}", users.size(), sent, failures);
        PanovaJobContext.log("密码到期提醒完成: 命中={}, 发送={}, 失败={}", users.size(), sent, failures);
        if (failures > 0) {
            PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.password-reminder-failed", failures));
            throw new IllegalStateException("密码到期提醒发送失败 %d 条".formatted(failures));
        }
    }

    /**
     * 组装一条提醒：到期日按固定时区取日期进业务键，变量传到期时间点，由消息中心按接收人时区格式化；
     * 已过期的用户剩余天数记为 0，与登录上下文返回的值一致
     *
     * @param policy    密码策略
     * @param user      用户，起算时间由仓储条件保证不为空
     * @param now       本轮基准时间
     * @param withEmail 是否随站内信发邮件，同一用户只在第一个工作区发
     * @return {@link MessageSendCommandDTO} 发送参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    private static MessageSendCommandDTO remindCommand(PasswordSetting policy, SysUser user, Instant now, boolean withEmail) {
        PasswordSetting.Expiry expiry = policy.expiryOf(user.passwordAnchor(), now);
        LocalDate expireDate = expiry.expireAt().atZone(TimeZones.DEFAULT_ZONE).toLocalDate();
        MessageSendCommandDTO command = MessageSendCommandDTO.of(SysAuthMessageSceneProvider.PASSWORD_EXPIRING)
            .bizKey(user.getId() + Chars.COLON + expireDate)
            .variable("daysRemaining", Math.max(0, expiry.daysRemaining()))
            .variable("expireDate", expiry.expireAt())
            .user(user.getId());
        if (!withEmail) {
            command.channels(MessageChannel.IN_APP);
        }
        return command;
    }
}
