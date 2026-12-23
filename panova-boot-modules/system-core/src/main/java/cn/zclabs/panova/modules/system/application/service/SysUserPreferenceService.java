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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserPreferenceUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysUserPreferenceSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTimeZoneOptionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import tools.jackson.databind.node.ObjectNode;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * 保存当前用户显式修改的偏好，按代码默认、平台、租户、个人顺序合并生效值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysUserPreferenceService {

    private final SysUserRepository sysUserRepository;

    private final SysSettingRuntimeService sysSettingRuntimeService;

    private final SysSettingAssembler sysSettingAssembler;

    private final Validator validator;

    private final UserContextCache userContextCache;

    /**
     * 用调用方已经加载的用户计算当前工作区的生效偏好，不再查用户表
     *
     * @param user 调用方已经加载的用户
     * @return {@link SysUserPreferenceSettingVO} 生效偏好
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public SysUserPreferenceSettingVO getEffectivePreference(SysUser user) {
        return sysSettingAssembler.toVO(getEffectiveSetting(user, getCurrentBaseline()));
    }

    /**
     * 把用户改过的字段叠到给定默认值上；批量处理多个用户时由调用方先读一次默认值
     *
     * @param user     调用方已经加载的用户
     * @param baseline 工作区偏好默认值，见 {@link #getCurrentBaseline()}
     * @return {@link UserPreferenceSetting} 生效偏好
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public UserPreferenceSetting getEffectiveSetting(SysUser user, UserPreferenceSetting baseline) {
        return mergePersonalOverlay(baseline, user.getPreferences());
    }

    /**
     * 读取当前工作区的偏好默认值；读取失败时回退代码默认值，不阻断偏好操作和消息发送
     *
     * @return {@link UserPreferenceSetting} 偏好默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public UserPreferenceSetting getCurrentBaseline() {
        try {
            return Objects.requireNonNullElseGet(sysSettingRuntimeService.getCurrentUserPreference(),
                UserPreferenceSetting::defaultSetting);
        } catch (RuntimeException exception) {
            log.warn("偏好基线读取失败，回退默认值: userId={}", UserContextHolder.userId(), exception);
            return UserPreferenceSetting.defaultSetting();
        }
    }

    /**
     * 读取当前工作区的偏好默认值后取生效时区
     *
     * @param user 已加载的用户
     * @return {@link String} 生效的地区时区标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public String getEffectiveTimeZone(SysUser user) {
        return getEffectiveSetting(user, getCurrentBaseline()).timeZone();
    }

    /**
     * 列出当前语言下可保存的时区；数据来自 JDK，不访问时区表或外网
     *
     * @return {@link List} 时区选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public List<SysUserTimeZoneOptionVO> listTimeZoneOptions() {
        Locale locale = LocaleContextHolder.getLocale();
        Instant now = Instant.now();
        return TimeZones.availableZoneIds().stream()
            .map(id -> toOption(id, locale, now))
            .toList();
    }

    /**
     * 将本次偏好变更原子合并入 JSON，按字段后写覆盖，不更新乐观锁版本
     *
     * @param updateDTO 偏好变更请求
     * @return {@link SysUserPreferenceSettingVO} 合并后的生效偏好
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BizTransactional
    public SysUserPreferenceSettingVO updateCurrentPreference(SysUserPreferenceUpdateDTO updateDTO) {
        // 1. 仅保留已提交字段，全空请求直接返回当前生效值
        ObjectNode patch = sparsePatch(updateDTO);
        Long userId = UserContextHolder.userId();
        SysUser user = Optional.ofNullable(sysUserRepository.findById(userId))
            .orElseThrow(() -> BizException.i18n("system.user.not-found"));
        UserPreferenceSetting baseline = getCurrentBaseline();
        if (patch.isEmpty()) {
            return sysSettingAssembler.toVO(mergePersonalOverlay(baseline, user.getPreferences()));
        }

        // 2. 将本次变更合并到当前生效值后整体校验，不合法时拒绝保存
        ObjectNode merged = JsonUtils.requireObjectNode(mergePersonalOverlay(baseline, user.getPreferences()));
        merged.setAll(patch);
        UserPreferenceSetting effective = readValidated(merged)
            .orElseThrow(() -> BizException.i18n("system.user-preference.content.invalid"));

        // 3. 数据库只合并本次提交的字段，未修改字段保持原值
        //    未更新任何行说明用户已被并发删除，按失败处理而非静默当作成功
        if (!sysUserRepository.updatePreferencesByMerge(userId, JsonUtils.toJson(patch))) {
            throw BizException.i18n("system.user.not-found");
        }
        if (updateDTO.timeZone() != null) {
            refreshContextAfterCommit(userId, effective.timeZone());
        }
        return sysSettingAssembler.toVO(effective);
    }

    /**
     * 清空当前用户的个人偏好覆盖，恢复继承租户/平台默认
     *
     * @return {@link SysUserPreferenceSettingVO} 恢复继承后的生效偏好（即当前默认值）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BizTransactional
    public SysUserPreferenceSettingVO removeCurrentPreference() {
        Long userId = UserContextHolder.userId();
        sysUserRepository.removePreferences(userId);
        UserPreferenceSetting baseline = getCurrentBaseline();
        refreshContextAfterCommit(userId, baseline.timeZone());
        return sysSettingAssembler.toVO(baseline);
    }

    /**
     * 将个人偏好叠加到工作区默认值并整体校验，失败时返回工作区默认值并记录日志
     *
     * @param baseline    偏好默认值（平台/租户合并结果）
     * @param overlayJson 个人改过的字段 JSON；{@code null} 或空白表示完全跟平台/租户走
     * @return {@link UserPreferenceSetting} 生效偏好
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private UserPreferenceSetting mergePersonalOverlay(UserPreferenceSetting baseline, String overlayJson) {
        // 1. 没有个人设置或无法解析时，沿用工作区默认值
        if (StringUtils.isBlank(overlayJson)) {
            return baseline;
        }
        ObjectNode overlay = JsonUtils.toObjectNode(overlayJson);
        if (ObjectUtils.isEmpty(overlay)) {
            log.warn("个人偏好覆盖层解析失败，按空覆盖处理: userId={}", UserContextHolder.userId());
            return baseline;
        }

        // 2. 合并后按完整偏好设置校验，不合法时整份回退到工作区默认值
        ObjectNode merged = JsonUtils.requireObjectNode(baseline);
        merged.setAll(overlay);
        return readValidated(merged).orElseGet(() -> {
            log.warn("个人偏好合并结果校验失败，按空覆盖处理: userId={}", UserContextHolder.userId());
            return baseline;
        });
    }

    /**
     * 由请求中的非空字段构造部分更新内容；未提交字段保持原有覆盖或继承状态
     *
     * @param updateDTO 偏好变更请求
     * @return {@link ObjectNode} 仅包含已提交字段的 JSON 对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private ObjectNode sparsePatch(SysUserPreferenceUpdateDTO updateDTO) {
        return JsonUtils.requirePresentFields(updateDTO);
    }

    /**
     * 将合并结果转换为强类型偏好值并执行 Bean Validation，供读取降级和写入校验复用
     *
     * @param merged 合并后的偏好 JSON 对象
     * @return {@link Optional} 校验通过的生效偏好；解析失败或存在约束违反时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private Optional<UserPreferenceSetting> readValidated(ObjectNode merged) {
        UserPreferenceSetting parsed = JsonUtils.convertValue(merged, UserPreferenceSetting.class);
        if (ObjectUtils.isEmpty(parsed) || !validator.validate(parsed).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(parsed);
    }

    /**
     * 事务提交后再清掉该用户各租户维度的上下文，并让当前请求立刻使用新时区
     * 回滚不会执行；没有事务时立即执行，响应序列化仍能读到新值
     *
     * @param userId   用户 ID
     * @param timeZone 提交后的生效时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private void refreshContextAfterCommit(Long userId, String timeZone) {
        AfterCommitAction.run(() -> {
            userContextCache.evict(userId);
            UserContext current = UserContextHolder.peek();
            if (current == null || !Objects.equals(current.userId(), userId)) {
                return;
            }

            UserContextHolder.set(current.withTimeZone(timeZone));
        });
    }

    /**
     * 组装一个时区选项；名称用当前语言，偏移包含调用这一刻的夏令时变化，UTC 写成 +00:00
     *
     * @param id     选项里的时区标识
     * @param locale 名称使用的语言
     * @param now    计算偏移的时刻
     * @return {@link SysUserTimeZoneOptionVO} 时区选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysUserTimeZoneOptionVO toOption(String id, Locale locale, Instant now) {
        ZoneId zone = "UTC".equals(id) ? ZoneOffset.UTC : ZoneId.of(id);
        String offset = zone.getRules().getOffset(now).getId();
        if ("Z".equals(offset)) {
            offset = "+00:00";
        }
        return SysUserTimeZoneOptionVO.builder().id(id).name(zone.getDisplayName(TextStyle.FULL, locale)).offset(offset)
            .build();
    }

}
