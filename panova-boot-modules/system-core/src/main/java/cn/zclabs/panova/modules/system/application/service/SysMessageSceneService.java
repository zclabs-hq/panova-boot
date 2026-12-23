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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageSceneAssembler;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageReceiverPreviewDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageReceiverRuleDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageSceneUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelOptionVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageReceiverPreviewVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageSceneOptionVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageSceneVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.model.*;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageChannelRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageDisplayNames;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 管理工作区消息场景及渠道配置，继承关系见 {@link MessageSceneConfig}
 * <p>
 * 租户渠道受平台上限约束，模板与接收人规则校验分别委托给 {@link SysMessageSceneTemplateService}
 * 和 {@link SysMessageSceneReceiverService}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Service
@RequiredArgsConstructor
public class SysMessageSceneService {

    private final MessageSceneRegistry messageSceneRegistry;

    private final OperationLogRecorder operationLog;

    private final SysMessageChannelRepository sysMessageChannelRepository;
    private final SysMessageSceneRepository sysMessageSceneRepository;

    private final SysMessageSceneAssembler sysMessageSceneAssembler;

    private final SysMessageSceneTemplateService templateService;
    private final SysMessageSceneReceiverService receiverService;

    /**
     * 列出代码中注册的全部场景及当前工作区的配置
     *
     * @return {@link List} 场景，按编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<SysMessageSceneVO> listScenes() {
        Map<String, SysMessageChannel> accounts = accountMap();
        return listConfigs().stream().map(config -> toVO(config, accounts, false)).toList();
    }

    /**
     * 当前工作区全部场景的配置及继承关系，一次读出当前工作区和平台保存的配置
     *
     * @return {@link List} 配置，按场景编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<MessageSceneConfig> listConfigs() {
        Long tenantId = UserContextHolder.tenantId();
        Map<String, SysMessageScene> saved = toMap(sysMessageSceneRepository.findAllByTenant(tenantId));
        Map<String, SysMessageScene> platform = tenantId == null ? saved
            : toMap(sysMessageSceneRepository.findAllByTenant(null));
        return messageSceneRegistry.listScenes().stream()
            .map(definition -> MessageSceneConfig.builder()
                .definition(definition)
                .tenantId(tenantId)
                .saved(saved.get(definition.code()))
                .platform(platform.get(definition.code()))
                .build())
            .toList();
    }

    /**
     * 查询一个场景及当前工作区的配置，并标记规则中已失效的引用
     *
     * @param sceneCode 场景编码
     * @return {@link SysMessageSceneVO} 场景
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public SysMessageSceneVO getScene(String sceneCode) {
        return toVO(loadConfig(messageSceneRegistry.requireScene(sceneCode)), accountMap(), true);
    }

    /**
     * 发送、提醒和投递时读取场景当前的状态与渠道；不检查规则里的用户、部门等是否已失效，避免每次读取都逐条查库
     *
     * @param sceneCode 场景编码
     * @return {@link MessageSceneRuntime} 场景状态与渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public MessageSceneRuntime getRuntimeScene(String sceneCode) {
        return runtimeFor(loadConfig(messageSceneRegistry.requireScene(sceneCode)));
    }

    /**
     * 准备消息时复用已取得的工作区配置，渠道账号仍按当前状态判断
     *
     * @param config 本次场景配置
     * @return {@link MessageSceneRuntime} 运行时渠道和启用状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    MessageSceneRuntime runtimeFor(MessageSceneConfig config) {
        return toRuntime(config, accountMap());
    }

    /**
     * 检查选择的渠道都是场景现在能发送的渠道
     *
     * @param scene    场景
     * @param channels 选择的渠道
     * @throws BizException 有渠道不可用时，提示第一个不可用的渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public static void checkUsableChannels(MessageSceneRuntime scene, Collection<MessageChannel> channels) {
        List<MessageChannel> usable = scene.usableChannels();
        channels.stream().filter(channel -> !usable.contains(channel)).findFirst().ifPresent(channel -> {
            throw BizException.i18n("message.channel.unavailable", MessageDisplayNames.channel(channel));
        });
    }

    /**
     * 列出可绑定的渠道账号；账号只由平台维护，租户也从这里选择
     *
     * @return {@link List} 账号，含停用的
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<SysMessageChannelOptionVO> listChannelOptions() {
        return sysMessageChannelRepository.findAll().stream()
            .map(sysMessageSceneAssembler::toChannelOptionVO)
            .toList();
    }

    /**
     * 保存当前工作区的场景配置，首次保存时新建
     * <p>
     * 按本次提交的配置校验平台限制、渠道账号、模板和接收人规则
     *
     * @param updateDTO 场景编码与待保存的配置
     * @throws BizException 配置无效、渠道或引用不满足要求或版本冲突时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BizTransactional
    public void updateScene(SysMessageSceneUpdateDTO updateDTO) {
        // 1. 读取当前工作区配置，用 (id, version) 严格区分首次配置与编辑，防止删除后复活
        String sceneCode = StringUtils.trim(updateDTO.sceneCode());
        MessageSceneConfig config = loadConfig(messageSceneRegistry.requireScene(sceneCode));
        SysMessageScene existing = config.saved();
        VersionChecks.assertMatchedOrAbsent(existing, updateDTO.id(), updateDTO.version());

        // 2. 转换页面提交的渠道和规则，已保存的外部地址沿用原密文
        SysMessageScene scene = Objects.requireNonNullElseGet(existing, SysMessageScene::new);
        scene.setTenantId(config.tenantId());
        scene.setSceneCode(sceneCode);
        scene.setName(StringUtils.trim(updateDTO.name()));
        scene.setStatus(updateDTO.status());
        scene.setRemark(StringUtils.trimToNull(updateDTO.remark()));
        scene.setChannels(toChannels(updateDTO.channels()));
        scene.setReceiverRules(receiverService.toRules(config.definition(), updateDTO.receiverRules(), config.savedRules()));
        templateService.applyTemplates(config, scene, updateDTO.templateCodes(), updateDTO.defaultTemplateCode());

        // 3. 核对平台允许的状态和渠道，安全场景还需配置带可用账号的默认渠道
        scene.validateBasics(config.definition());
        validateAgainstPlatform(config, scene);
        validateAccounts(scene.getChannels());
        assertSecurityDeliverable(config.definition(), scene.getChannels());

        // 4. 用拟保存的渠道复查模板，平台还要复查租户模板，最后校验接收人规则引用
        templateService.checkTemplates(MessageSceneConfig.builder()
            .definition(config.definition())
            .tenantId(config.tenantId())
            .saved(scene)
            .platform(config.tenant() ? config.platform() : scene)
            .build());
        if (!config.tenant()) {
            templateService.checkTenantTemplates(config.definition(), scene);
        }
        receiverService.checkRuleReferences(scene.getReceiverRules());

        // 5. 首次保存时新建，已有配置按版本更新
        if (existing == null) {
            saveNew(scene);
        } else {
            VersionChecks.assertUpdated(sysMessageSceneRepository.update(scene));
        }
        operationLog.update(scene.getId(), sceneCode)
            .record("system.operation.message-scene.update");
    }

    /**
     * 按原配置行 ID 和版本逻辑删除本工作区场景配置及模板关联，恢复继承值和默认接收人规则
     * 恢复前校验将使用的渠道和账号，平台恢复还要检查受影响租户的模板
     *
     * @param id      配置行主键
     * @param version 配置行乐观锁版本号
     * @throws BizException 恢复后的渠道或账号不满足要求，或租户模板不适用恢复后的平台配置，或版本冲突时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BizTransactional
    public void restoreScene(Long id, Integer version) {
        // 1. 按当前工作区和主键读取配置，核对原 ID 与版本
        Long tenantId = UserContextHolder.tenantId();
        SysMessageScene saved = sysMessageSceneRepository.findById(tenantId, id);
        int expectedVersion = VersionChecks.assertMatchedIdAndVersion(saved, id, version);
        String sceneCode = saved.getSceneCode();
        MessageSceneConfig config = loadConfig(messageSceneRegistry.requireScene(sceneCode));

        // 2. 平台恢复默认前，先检查依赖平台配置的租户模板
        if (!config.tenant()) {
            templateService.checkTenantTemplates(config.definition(), null);
        }

        // 3. 平台恢复代码默认渠道，租户恢复平台渠道；按拟恢复配置检查账号和安全场景的渠道
        List<MessageSceneChannel> restored = config.tenant() ? config.platformChannels() : config.codeDefaultChannels();
        validateAccounts(restored);
        assertSecurityDeliverable(config.definition(), restored);

        // 4. 按原 ID 和版本条件逻辑删除自定义配置
        VersionChecks.assertUpdated(sysMessageSceneRepository.removeByIdAndVersion(config.tenantId(), id, expectedVersion));
        operationLog.update(saved.getId(), sceneCode)
            .record("system.operation.message-scene.restore");
    }

    /**
     * 当前工作区一个场景的配置及继承关系，模板服务据此取关联的模板和默认模板
     *
     * @param definition 场景定义
     * @return {@link MessageSceneConfig} 配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public MessageSceneConfig getConfig(MessageSceneDefinition definition) {
        return loadConfig(definition);
    }

    /**
     * 将新模板关联到场景，保留当前默认模板；模板须满足场景变量、渠道和短信账号
     * 租户沿用平台模板时，先复制当前生效的关联，再追加新模板编码
     * 首次保存场景配置时，同时写入当前状态、继承的渠道和默认接收人规则
     *
     * @param definition 场景定义
     * @param template   已保存的模板
     * @throws BizException 模板不满足场景或场景配置版本冲突时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BizTransactional
    public void linkTemplate(MessageSceneDefinition definition, SysMessageTemplate template) {
        // 1. 新模板要满足场景当前的有效渠道
        MessageSceneConfig config = loadConfig(definition);
        templateService.checkTemplate(config, template, config.effectiveChannels());

        // 2. 在当前生效的模板列表末尾追加新编码，保留原默认模板
        List<String> templateCodes = new ArrayList<>(config.templateCodes());
        templateCodes.add(template.getCode());
        String defaultTemplateCode = config.defaultTemplateCode();
        SysMessageScene saved = config.saved();

        if (saved == null) {
            // 首次建立场景配置时，一并保存当前状态、继承渠道和默认接收人规则
            SysMessageScene created = SysMessageScene.builder()
                .tenantId(config.tenantId())
                .sceneCode(definition.code())
                .name(I18nUtils.getMessage(definition.nameKey()))
                .status(config.status())
                .channels(config.inheritedChannels())
                .receiverRules(receiverService.listEffectiveRules(definition, null))
                .templateCodes(templateCodes)
                .defaultTemplateCode(defaultTemplateCode)
                .build();
            saveNew(created);
            operationLog.update(created.getId(), definition.code())
                .record("system.operation.message-scene.link-template");
            return;
        }

        // 3. 已有配置时按版本更新模板关联和默认模板编码，保持原渠道和规则
        saved.setTemplateCodes(templateCodes);
        saved.setDefaultTemplateCode(defaultTemplateCode);
        VersionChecks.assertUpdated(sysMessageSceneRepository.update(saved));
        operationLog.update(saved.getId(), definition.code())
            .record("system.operation.message-scene.link-template");
    }

    /**
     * 停用账号前检查使用它的平台安全场景
     * 场景须保留至少一个默认开启的外部渠道，且该渠道仍有启用的同类型账号
     *
     * @param target 待停用的渠道账号
     * @throws BizException 受影响的平台安全场景未保留符合要求的渠道时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public void assertSecurityDeliverableWithout(SysMessageChannel target) {
        Map<String, SysMessageChannel> accounts = accountMap();
        messageSceneRegistry.listScenes().stream()
            .filter(definition -> !definition.category().canDisable())
            .forEach(definition -> assertSecuritySceneDeliverableWithout(definition, target, accounts));
    }

    /**
     * 修改模板前校验直接关联、继承关联和预置引用它的各工作区场景
     *
     * @param template 修改后的模板
     * @throws BizException 有场景配置不满足时，指出场景、模板和租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public void checkTemplateUsages(SysMessageTemplate template) {
        templateService.checkTemplateUsages(template);
    }

    /**
     * 列出平台和保存了场景配置的租户中不满足场景要求的可用模板，启动时据此告警
     *
     * @return {@link List} 模板问题，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<MessageTemplateIssue> listAllTemplateIssues() {
        return templateService.listAllTemplateIssues();
    }

    /**
     * 当前工作区实际使用的接收人规则
     *
     * @param definition 场景定义
     * @param saved      当前工作区保存的配置，可为空
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<MessageReceiverRule> listEffectiveRules(MessageSceneDefinition definition, SysMessageScene saved) {
        return receiverService.listEffectiveRules(definition, saved);
    }

    /**
     * 校验并转换手动发送本次选择的接收人范围
     *
     * @param rules 本次选择的范围
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<MessageReceiverRule> listManualRules(List<SysMessageReceiverRuleDTO> rules) {
        return receiverService.listManualRules(rules);
    }

    /**
     * 用模拟的相关人、组织基准和外部联系人计算一次接收人，供页面调试，不发送
     *
     * @param previewDTO 场景编码与模拟参数；规则为空时使用当前生效的规则
     * @return {@link SysMessageReceiverPreviewVO} 预览结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public SysMessageReceiverPreviewVO previewReceivers(SysMessageReceiverPreviewDTO previewDTO) {
        String sceneCode = StringUtils.trim(previewDTO.sceneCode());
        MessageSceneConfig config = loadConfig(messageSceneRegistry.requireScene(sceneCode));
        return receiverService.previewReceivers(config, previewDTO);
    }

    /**
     * 合并包含规则、减去排除规则，再追加业务接收人，仅保留本工作区有效成员
     *
     * @param definition     场景定义
     * @param rules          规则
     * @param context        相关人和组织基准
     * @param contacts       外部联系人，键为联系人编码
     * @param extraUserIds   业务代码补入的用户
     * @param extraReceivers 业务代码补入的外部地址
     * @return {@link MessageReceiverResult} 计算结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public MessageReceiverResult listReceivers(MessageSceneDefinition definition, List<MessageReceiverRule> rules,
                                               MessageReceiverContextDTO context, Map<String, MessageSendCommandDTO.Contact> contacts,
                                               Collection<Long> extraUserIds,
                                               Collection<MessageSendCommandDTO.ExtraReceiver> extraReceivers) {
        return receiverService.listReceivers(definition, rules, context, contacts, extraUserIds, extraReceivers);
    }

    /**
     * 保存前检查规则里的用户、角色、岗位、部门和组织 ID 是否仍然有效
     *
     * @param rules 规则
     * @throws BizException 有失效引用时，提示规则序号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public void checkRuleReferences(List<MessageReceiverRule> rules) {
        receiverService.checkRuleReferences(rules);
    }

    /**
     * 检查单个平台安全场景在停用指定渠道账号后是否仍可投递
     *
     * @param definition 安全场景定义
     * @param target     待停用的渠道账号
     * @param accounts   按编码索引的账号
     * @throws BizException 场景使用待停用账号且停用后无可用默认外部渠道账号时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void assertSecuritySceneDeliverableWithout(MessageSceneDefinition definition, SysMessageChannel target,
                                                       Map<String, SysMessageChannel> accounts) {
        SysMessageScene platform = sysMessageSceneRepository.findBySceneCode(null, definition.code());
        List<MessageSceneChannel> channels = platform == null
            ? new MessageSceneConfig(definition, null, null, null).codeDefaultChannels()
            : platform.getChannels();

        // 按显式绑定的编码或同类型默认账号判断场景是否使用待停用账号
        boolean referenced = channels.stream().anyMatch(item -> target.getCode().equals(item.channelCode())
            || (item.channelCode() == null && item.channel().requiresAccount()
            && target.belongsTo(item.channel()) && target.defaultAccount()));
        if (!referenced) {
            return;
        }

        // 排除待停用账号后，检查默认外部渠道中是否仍有启用且类型匹配的账号
        boolean deliverable = channels.stream()
            .filter(item -> item.channel().requiresAccount() && definition.defaultChannels().contains(item.channel()))
            .anyMatch(item -> accountUsable(item, accounts, target.getCode()));
        if (!deliverable) {
            throw BizException.i18n("message.channel.security.undeliverable",
                I18nUtils.getMessage(definition.nameKey()), target.getCode());
        }
    }

    /**
     * 租户配置受平台约束：平台停用的场景不能启用，只能选择平台已开放的渠道
     *
     * @param config 当前工作区的配置
     * @param scene  待保存的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static void validateAgainstPlatform(MessageSceneConfig config, SysMessageScene scene) {
        if (!config.tenant()) {
            return;
        }
        if (scene.enabled() && !config.platformEnabled()) {
            throw BizException.i18n("message.scene.platform-disabled");
        }
        Set<MessageChannel> open = config.availableChannels();
        scene.getChannels().stream().map(MessageSceneChannel::channel).filter(channel -> !open.contains(channel))
            .findFirst().ifPresent(channel -> {
                throw BizException.i18n("message.scene.channel.not-open", MessageDisplayNames.channel(channel));
            });
    }

    /**
     * {@code SECURITY} 场景须保留至少一个由场景定义默认开启且需要账号的渠道，用于投递验证码等通知
     * 渠道账号另由调用方使用 {@link #validateAccounts} 校验
     *
     * @param definition 场景定义
     * @param channels   待保存或恢复的渠道
     * @throws BizException 安全场景未开启符合要求的渠道时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static void assertSecurityDeliverable(MessageSceneDefinition definition, List<MessageSceneChannel> channels) {
        if (definition.category().canDisable()) {
            return;
        }
        Set<MessageChannel> defaults = EnumSet.copyOf(definition.defaultChannels());
        boolean deliverable = channels.stream()
            .anyMatch(item -> item.channel().requiresAccount() && defaults.contains(item.channel()));
        if (!deliverable) {
            throw BizException.i18n("message.scene.security.undeliverable",
                I18nUtils.getMessage(definition.nameKey()));
        }
    }

    /**
     * 排除待停用账号后，检查渠道显式绑定的账号或同类型默认账号是否存在且已启用
     *
     * @param item         渠道
     * @param accounts     按编码索引的账号
     * @param disabledCode 待停用账号的编码
     * @return {@code boolean} 存在启用且类型匹配的账号时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static boolean accountUsable(MessageSceneChannel item, Map<String, SysMessageChannel> accounts,
                                         String disabledCode) {
        if (item.channelCode() != null) {
            SysMessageChannel account = accounts.get(item.channelCode());
            return account != null && !disabledCode.equals(account.getCode()) && account.enabled()
                && account.belongsTo(item.channel());
        }
        return accounts.values().stream().anyMatch(account -> account.belongsTo(item.channel())
            && account.defaultAccount() && account.enabled() && !disabledCode.equals(account.getCode()));
    }

    /**
     * 校验渠道账号：站内信不绑定账号；短信必须绑定；邮件不绑定时须有启用的默认邮件账号；
     * 绑定的账号必须存在、已启用且类型一致
     *
     * @param channels 待保存的渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void validateAccounts(List<MessageSceneChannel> channels) {
        Map<String, SysMessageChannel> accounts = accountMap();
        for (MessageSceneChannel item : channels) {
            MessageChannel channel = item.channel();

            // 站内信无需渠道账号
            if (!channel.requiresAccount()) {
                continue;
            }

            // 未指定账号时，短信拒绝保存，邮件须有已启用的默认账号
            if (item.channelCode() == null) {
                if (channel == MessageChannel.SMS) {
                    throw BizException.i18n("message.scene.channel.account-required",
                        MessageDisplayNames.channel(channel));
                }
                boolean hasDefault = accounts.values().stream().anyMatch(account ->
                    account.belongsTo(channel) && account.defaultAccount() && account.enabled());
                if (!hasDefault) {
                    throw BizException.i18n("message.scene.channel.default-missing",
                        MessageDisplayNames.channel(channel));
                }
                continue;
            }

            // 显式指定的账号必须启用且属于当前渠道
            SysMessageChannel account = accounts.get(item.channelCode());
            if (account == null || !account.enabled() || !account.belongsTo(channel)) {
                throw BizException.i18n("message.scene.channel.account-invalid", MessageDisplayNames.channel(channel),
                    item.channelCode());
            }
        }
    }

    /**
     * 转换渠道：站内信去掉账号编码，同一渠道只能出现一次
     *
     * @param channels 页面提交的渠道
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static List<MessageSceneChannel> toChannels(List<SysMessageSceneUpdateDTO.Channel> channels) {
        Set<MessageChannel> seen = EnumSet.noneOf(MessageChannel.class);
        List<MessageSceneChannel> result = new ArrayList<>();
        for (SysMessageSceneUpdateDTO.Channel item : channels) {
            if (!seen.add(item.channel())) {
                throw BizException.i18n("message.scene.channel.duplicate", MessageDisplayNames.channel(item.channel()));
            }
            String code = item.channel().requiresAccount() ? StringUtils.trimToNull(item.channelCode()) : null;
            result.add(new MessageSceneChannel(item.channel(), code));
        }
        return result;
    }

    /**
     * 场景配置转视图
     *
     * @param config    当前工作区的配置
     * @param accounts  渠道账号，键为编码
     * @param checkRefs 是否检查规则引用失效和模板兼容性；列表页不检查
     * @return {@link SysMessageSceneVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private SysMessageSceneVO toVO(MessageSceneConfig config, Map<String, SysMessageChannel> accounts, boolean checkRefs) {
        MessageSceneDefinition definition = config.definition();
        SysMessageScene saved = config.saved();
        MessageSceneRuntime runtime = toRuntime(config, accounts);
        Integer status = config.status();
        String defaultName = I18nUtils.getMessage(definition.nameKey());
        boolean usesTemplates = definition != SysNoticeMessageSceneProvider.MANUAL;

        List<MessageReceiverRule> rules = receiverService.listEffectiveRules(definition, saved);
        List<List<Long>> invalid = checkRefs ? receiverService.listInvalidReferences(config.tenantId(), rules)
            : Collections.nCopies(rules.size(), List.of());
        return SysMessageSceneVO.builder()
            .sceneCode(definition.code())
            .name(saved == null ? defaultName : saved.getName())
            .defaultName(defaultName)
            .category(definition.category())
            .priority(definition.priority())
            .status(status)
            .effectiveStatus(runtime.enabled() ? CommonStatus.ENABLED.getCode() : CommonStatus.DISABLED.getCode())
            .customized(saved != null)
            .canDisable(definition.category().canDisable())
            .explicitReceivers(definition.explicitReceivers())
            .availableChannels(List.copyOf(config.availableChannels()))
            .channels(runtime.channels().stream().map(sysMessageSceneAssembler::toChannelVO).toList())
            .receiverRules(IntStream.range(0, rules.size())
                .mapToObj(i -> sysMessageSceneAssembler.toRuleVO(rules.get(i), invalid.get(i)))
                .toList())
            .relatedUsers(relatedOptions(definition))
            .contacts(contactOptions(definition))
            .providers(providerOptions(definition))
            .providesAnchorOrg(definition.providesAnchorOrg())
            .providesAnchorDept(definition.providesAnchorDept())
            .usesTemplates(usesTemplates)
            .templateInherited(config.inheritsTemplates())
            .presetTemplateCode(usesTemplates ? config.presetTemplateCode() : null)
            .templateCodes(config.templateCodes())
            .defaultTemplateCode(config.defaultTemplateCode())
            .templateIssues(checkRefs && usesTemplates
                ? templateService.listTemplateIssues(config).stream().map(sysMessageSceneAssembler::toTemplateIssueVO).toList()
                : List.of())
            .remark(saved == null ? null : saved.getRemark())
            .id(saved == null ? null : saved.getId())
            .version(saved == null ? null : saved.getVersion())
            .build();
    }

    /**
     * 人员基准可选项：操作人在最前，后面是场景声明的相关人
     *
     * @param definition 场景定义
     * @return {@link List} 可选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<SysMessageSceneOptionVO> relatedOptions(MessageSceneDefinition definition) {
        return Stream.concat(
            Stream.of(sysMessageSceneAssembler.toOptionVO(ReceiverRuleDTO.OPERATOR, "message.related.operator")),
            definition.relatedUsers().stream()
                .map(related -> sysMessageSceneAssembler.toOptionVO(related.code(), related.nameKey()))).toList();
    }

    /**
     * 外部联系人可选项
     *
     * @param definition 场景定义
     * @return {@link List} 可选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<SysMessageSceneOptionVO> contactOptions(MessageSceneDefinition definition) {
        return definition.contacts().stream()
            .map(contact -> sysMessageSceneAssembler.toOptionVO(contact.code(), contact.nameKey()))
            .toList();
    }

    /**
     * 扩展接收人提供者可选项
     *
     * @param definition 场景定义
     * @return {@link List} 可选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<SysMessageSceneOptionVO> providerOptions(MessageSceneDefinition definition) {
        return messageSceneRegistry.listReceiverProviders(definition.code()).stream()
            .map(provider -> sysMessageSceneAssembler.toOptionVO(provider.code(), provider.nameKey()))
            .toList();
    }

    /**
     * 计算场景在当前工作区的运行时状态：是否实际启用，以及已开启渠道能否发送
     *
     * @param config   当前工作区的配置
     * @param accounts 渠道账号，键为编码
     * @return {@link MessageSceneRuntime} 场景状态与渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static MessageSceneRuntime toRuntime(MessageSceneConfig config, Map<String, SysMessageChannel> accounts) {
        Set<MessageChannel> available = config.availableChannels();
        return new MessageSceneRuntime(config.effectiveEnabled(), config.configuredChannels().stream()
            .map(channel -> toChannelState(channel, available, accounts)).toList());
    }

    /**
     * 计算一个已开启渠道能否发送：平台仍开放该渠道，且绑定的账号存在并启用
     *
     * @param channel   渠道
     * @param available 当前工作区可选的渠道
     * @param accounts  渠道账号
     * @return {@link MessageSceneChannelState} 渠道状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static MessageSceneChannelState toChannelState(MessageSceneChannel channel, Set<MessageChannel> available,
                                                           Map<String, SysMessageChannel> accounts) {
        SysMessageChannel account = channel.channelCode() == null ? null : accounts.get(channel.channelCode());
        boolean accountOk = channel.channelCode() == null || (account != null && account.enabled());
        return new MessageSceneChannelState(channel.channel(), channel.channelCode(),
            available.contains(channel.channel()) && accountOk);
    }

    /**
     * 读取当前工作区和平台对这个场景保存的配置；平台工作区两者是同一份
     *
     * @param definition 场景定义
     * @return {@link MessageSceneConfig} 配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private MessageSceneConfig loadConfig(MessageSceneDefinition definition) {
        Long tenantId = UserContextHolder.tenantId();
        SysMessageScene saved = sysMessageSceneRepository.findBySceneCode(tenantId, definition.code());
        SysMessageScene platform = tenantId == null ? saved
            : sysMessageSceneRepository.findBySceneCode(null, definition.code());
        return MessageSceneConfig.builder()
            .definition(definition)
            .tenantId(tenantId)
            .saved(saved)
            .platform(platform)
            .build();
    }

    /**
     * 首次保存；并发首次保存时由唯一索引拒绝后到的请求
     *
     * @param scene 配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void saveNew(SysMessageScene scene) {
        try {
            sysMessageSceneRepository.save(scene);
        } catch (DuplicateKeyException ex) {
            throw BizException.i18n(ResultCode.CONCURRENT_UPDATE, ResultCode.CONCURRENT_UPDATE.getMessageKey(), ex);
        }
    }

    /**
     * 渠道账号按编码建立映射
     *
     * @return {@link Map} 账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private Map<String, SysMessageChannel> accountMap() {
        return sysMessageChannelRepository.findAll().stream()
            .collect(Collectors.toMap(SysMessageChannel::getCode, Function.identity(), (first, _) -> first));
    }

    /**
     * 场景配置按编码建立映射
     *
     * @param scenes 配置
     * @return {@link Map} 配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static Map<String, SysMessageScene> toMap(List<SysMessageScene> scenes) {
        return scenes.stream().collect(Collectors.toMap(SysMessageScene::getSceneCode, Function.identity(),
            (first, _) -> first));
    }
}
