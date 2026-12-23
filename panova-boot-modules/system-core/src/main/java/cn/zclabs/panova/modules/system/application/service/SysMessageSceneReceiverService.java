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
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleDTO;
import cn.zclabs.panova.modules.system.api.message.receiver.spi.MessageReceiverProvider;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageSceneAssembler;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageReceiverPreviewDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageReceiverRuleDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageReceiverPreviewVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.model.*;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageAddress;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageAddressCipher;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageDisplayNames;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 负责消息场景接收人规则的转换、引用校验、模拟预览与运行期计算
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Service
@RequiredArgsConstructor
public class SysMessageSceneReceiverService {

    private final MessageSceneRegistry messageSceneRegistry;

    private final SysUserRepository sysUserRepository;

    private final SysReceiverRuleService sysReceiverRuleService;

    private final MessageAddressCipher messageAddressCipher;

    private final SysMessageSceneAssembler sysMessageSceneAssembler;

    /**
     * 当前工作区实际使用的接收人规则：保存过的规则，没有保存时取代码默认规则；由发送方指定接收人的场景没有规则
     *
     * @param definition 场景定义
     * @param saved      当前工作区保存的配置，可为空
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<MessageReceiverRule> listEffectiveRules(MessageSceneDefinition definition, SysMessageScene saved) {
        if (definition.explicitReceivers()) {
            return List.of();
        }
        if (saved != null) {
            return saved.getReceiverRules();
        }
        return definition.defaultRules().stream().map(MessageReceiverRule::from).toList();
    }

    /**
     * 校验并转换手动发送本次选择的范围：规则写法与场景配置相同，外部地址加密，引用的角色、部门等须仍然有效
     * 结果只保存在这条消息上，不改动公共场景配置
     *
     * @param rules 本次选择的范围
     * @return {@link List} 规则
     * @throws BizException 规则不合法或引用已失效时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<MessageReceiverRule> listManualRules(List<SysMessageReceiverRuleDTO> rules) {
        List<MessageReceiverRule> result = toRules(SysNoticeMessageSceneProvider.MANUAL, rules, List.of());
        if (result.size() > MessageReceiverRule.MAX_RULES) {
            throw BizException.i18n("message.scene.rules.too-many", MessageReceiverRule.MAX_RULES);
        }
        checkRuleReferences(result);
        return result;
    }

    /**
     * 合并包含规则、减去排除规则，再追加业务接收人，仅保留本工作区有效成员
     * 外部地址按渠道和地址去重，失效规则记录原因后跳过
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
        Set<Long> includedUsers = new LinkedHashSet<>();
        Set<Long> excludedUsers = new HashSet<>();
        Map<String, MessageExternalReceiver> externals = new LinkedHashMap<>();
        Set<String> excludedAddresses = new HashSet<>();
        List<MessageReceiverIssue> issues = new ArrayList<>();
        ReceiverRuleBasis basis = toBasis(context);

        // 1. 逐条计算规则，包含和排除分别累计；地址规则按地址去重
        for (int index = 0; index < rules.size(); index++) {
            MessageReceiverRuleCall call = new MessageReceiverRuleCall(definition, rules.get(index), index + 1, context, issues);
            boolean excluded = call.rule().excluded();
            if (isAddressRule(call.rule())) {
                for (MessageExternalReceiver external : listRuleAddresses(call, contacts)) {
                    if (excluded) {
                        excludedAddresses.add(external.address().key());
                    } else {
                        externals.putIfAbsent(external.address().key(), external);
                    }
                }
            } else {
                (excluded ? excludedUsers : includedUsers).addAll(listRuleUsers(call, basis));
            }
        }

        // 2. 包含减去排除
        includedUsers.removeAll(excludedUsers);
        externals.keySet().removeAll(excludedAddresses);

        // 3. 并入业务代码补入的用户和地址，补入的地址不受排除规则影响
        extraUserIds.stream().filter(Objects::nonNull).forEach(includedUsers::add);
        for (MessageSendCommandDTO.ExtraReceiver extra : extraReceivers) {
            MessageAddress address = MessageAddress.of(extra.channel(), extra.address());
            if (address == null) {
                issues.add(MessageReceiverIssue.of(null, "message.receiver.address.invalid", extra.channel()));
            } else {
                externals.putIfAbsent(address.key(), new MessageExternalReceiver(address, extra.name(), null));
            }
        }

        // 4. 只保留当前工作区的有效成员，顺序与规则命中顺序一致
        List<Long> userIds = sysReceiverRuleService.listActiveMembers(context.tenantId(), includedUsers);
        return MessageReceiverResult.builder()
            .userIds(userIds)
            .externals(List.copyOf(externals.values()))
            .issues(issues)
            .build();
    }

    /**
     * 保存前检查规则里的用户、角色、岗位、部门和组织 ID 都属于当前工作区且仍然有效；场景规则和公告发布范围都用它
     *
     * @param rules 规则
     * @throws BizException 有失效引用时，提示规则序号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public void checkRuleReferences(List<MessageReceiverRule> rules) {
        List<List<Long>> invalid = listInvalidReferences(UserContextHolder.tenantId(), rules);
        for (int index = 0; index < invalid.size(); index++) {
            if (!invalid.get(index).isEmpty()) {
                throw BizException.i18n("message.rule.reference-invalid", index + 1);
            }
        }
    }

    /**
     * 用模拟的相关人、组织基准和外部联系人计算一次接收人，供页面调试，不发送
     *
     * @param config     当前工作区的场景配置
     * @param previewDTO 模拟参数；规则为空时使用当前生效的规则
     * @return {@link SysMessageReceiverPreviewVO} 预览结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    SysMessageReceiverPreviewVO previewReceivers(MessageSceneConfig config, SysMessageReceiverPreviewDTO previewDTO) {
        // 1. 确定本次预览的规则，未提交规则时使用当前生效配置
        MessageSceneDefinition definition = config.definition();
        List<MessageReceiverRule> rules = previewDTO.receiverRules() == null
            ? listEffectiveRules(definition, config.saved())
            : toRules(definition, previewDTO.receiverRules(), config.savedRules());

        // 2. 用模拟的人员、组织部门和外部联系人计算接收人
        MessageReceiverContextDTO context = sysMessageSceneAssembler.toReceiverContext(previewDTO, definition.code(),
            config.tenantId());
        Map<String, MessageSendCommandDTO.Contact> contacts = new LinkedHashMap<>();
        if (previewDTO.contacts() != null) {
            previewDTO.contacts().forEach((code, contact) -> contacts.put(code, toContact(contact)));
        }
        MessageReceiverResult result = listReceivers(definition, rules, context, contacts, List.of(), List.of());

        // 3. 补充用户显示名称，外部地址脱敏，规则问题按当前语言返回
        Map<Long, SysUserVO> users = result.userIds().isEmpty() ? Map.of()
            : sysUserRepository.findVOMapByIds(result.userIds());
        return SysMessageReceiverPreviewVO.builder()
            .users(result.userIds().stream()
                .map(id -> SysMessageReceiverPreviewVO.User.builder().id(id).name(userName(users.get(id))).build())
                .toList())
            .externals(result.externals().stream().map(sysMessageSceneAssembler::toExternalVO).toList())
            .issues(result.issues().stream()
                .map(issue -> SysMessageReceiverPreviewVO.Issue.builder().position(issue.position())
                    .message(I18nUtils.getMessage(issue.messageKey(), translateArgs(issue.args()))).build())
                .toList())
            .build();
    }

    /**
     * 转换并校验规则；固定外部地址中已保存的按标识沿用原密文，新地址校验格式后加密
     *
     * @param definition 场景定义
     * @param rules      页面提交的规则，可为空
     * @param previous   当前已保存的规则，用于沿用已保存的地址
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    List<MessageReceiverRule> toRules(MessageSceneDefinition definition, List<SysMessageReceiverRuleDTO> rules,
                                      List<MessageReceiverRule> previous) {
        if (ObjectUtils.isEmpty(rules)) {
            return List.of();
        }

        // 1. 收集已保存的地址密文和本场景可用的扩展规则编码
        Map<String, MessageReceiverRule.ExternalAddress> stored = previous.stream()
            .flatMap(rule -> rule.addresses().stream())
            .collect(Collectors.toMap(MessageReceiverRule.ExternalAddress::id, Function.identity(),
                (first, _) -> first));
        Set<String> providerCodes = messageSceneRegistry.listReceiverProviders(definition.code()).stream()
            .map(MessageReceiverProvider::code).collect(Collectors.toSet());

        // 2. 逐条转换并校验，新地址先加密，错误提示使用从 1 开始的规则序号
        List<MessageReceiverRule> result = new ArrayList<>();
        for (int index = 0; index < rules.size(); index++) {
            SysMessageReceiverRuleDTO dto = rules.get(index);
            int position = index + 1;
            List<MessageReceiverRule.ExternalAddress> addresses = dto.type() == ReceiverRuleType.EXTERNAL
                ? toAddresses(dto, position, stored) : null;
            MessageReceiverRule rule = sysMessageSceneAssembler.toRule(dto, addresses).normalized();
            rule.validate(position, definition, providerCodes);
            result.add(rule);
        }
        return result;
    }

    /**
     * 列出规则中已失效的组织、角色或用户引用，供详情页标记提示
     *
     * @param tenantId 租户 ID
     * @param rules    规则
     * @return {@link List} 按规则顺序返回各自已失效的引用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    List<List<Long>> listInvalidReferences(Long tenantId, List<MessageReceiverRule> rules) {
        return sysReceiverRuleService.invalidReferencesByRule(tenantId,
            rules.stream().map(MessageReceiverRule::toCriteria).toList());
    }

    /**
     * 计算一条内部用户规则命中的用户，跳过时记录原因并返回空集合；
     * 扩展接收人由场景的提供者计算，其余规则交给 {@link SysReceiverRuleService}
     *
     * @param call  当前规则
     * @param basis 工作区、人员基准和单据所属组织部门
     * @return {@link Collection} 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private Collection<Long> listRuleUsers(MessageReceiverRuleCall call, ReceiverRuleBasis basis) {
        if (call.rule().type() == ReceiverRuleType.CUSTOM) {
            return listCustomUsers(call);
        }
        ReceiverRuleUsers users = sysReceiverRuleService.listRuleUsers(basis, call.rule().toCriteria());
        if (users.skip() == null) {
            return users.userIds();
        }
        return switch (users.skip()) {
            case REFERENCE_INVALID -> call.skip("message.receiver.reference-invalid");
            case BASE_EMPTY -> call.skip("message.receiver.base.empty", baseName(call));
            case RANGE_MISSING -> call.skip("message.receiver.range.missing");
            case UNSUPPORTED -> call.skip("message.receiver.type.unsupported");
        };
    }

    /**
     * 计算外部联系人或固定外部地址规则命中的地址；地址缺失或格式不正确时跳过该地址
     *
     * @param call     当前规则
     * @param contacts 外部联系人
     * @return {@link List} 外部接收人
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<MessageExternalReceiver> listRuleAddresses(MessageReceiverRuleCall call, Map<String, MessageSendCommandDTO.Contact> contacts) {
        MessageReceiverRule rule = call.rule();

        // 1. 外部联系人规则按基准编码读取业务传入的邮箱或手机号
        if (rule.type() == ReceiverRuleType.CONTACT) {
            MessageSendCommandDTO.Contact contact = contacts.get(rule.base());
            if (contact == null) {
                return call.skip("message.receiver.contact.missing", rule.base());
            }
            return rule.channels().stream()
                .map(channel -> toExternal(call, channel,
                    channel == MessageChannel.EMAIL ? contact.email() : contact.phone(), contact.name()))
                .filter(Objects::nonNull).toList();
        }

        // 2. 固定外部地址规则解密已保存的地址密文并校验格式
        if (rule.type() == ReceiverRuleType.EXTERNAL) {
            return rule.addresses().stream()
                .map(address -> toExternal(call, rule.channel(), messageAddressCipher.decrypt(address.cipher()), null))
                .filter(Objects::nonNull).toList();
        }
        return call.skip("message.receiver.type.unsupported");
    }

    /**
     * 校验一个外部地址
     *
     * @param call    当前规则
     * @param channel 渠道
     * @param raw     原始地址
     * @param name    收件人姓名
     * @return {@link MessageExternalReceiver} 外部接收人；地址缺失或格式不正确时记录原因并返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static MessageExternalReceiver toExternal(MessageReceiverRuleCall call, MessageChannel channel, String raw, String name) {
        if (StringUtils.isBlank(raw)) {
            call.skip("message.receiver.address.missing", channel);
            return null;
        }
        MessageAddress address = MessageAddress.of(channel, raw);
        if (address == null) {
            call.skip("message.receiver.address.invalid", channel);
            return null;
        }
        return new MessageExternalReceiver(address, name, call.position());
    }

    /**
     * 人员基准在跳过原因中显示的名称
     *
     * @param call 当前规则
     * @return {@link Object} 需要翻译的名称，场景未声明时为基准编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static Object baseName(MessageReceiverRuleCall call) {
        String base = call.rule().base();
        return ReceiverRuleDTO.OPERATOR.equals(base) ? new MessageReceiverIssue.Label("message.related.operator")
            : call.definition().relatedUsers().stream().filter(related -> related.code().equals(base)).findFirst()
            .<Object>map(related -> new MessageReceiverIssue.Label(related.nameKey())).orElse(base);
    }

    /**
     * 消息的人员基准：业务传入的相关人，加上由系统提供的操作人
     *
     * @param context 相关人和组织基准
     * @return {@link ReceiverRuleBasis} 规则计算的基准
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private ReceiverRuleBasis toBasis(MessageReceiverContextDTO context) {
        Map<String, List<Long>> persons = new HashMap<>(context.related());
        if (context.operatorId() == null) {
            persons.remove(ReceiverRuleDTO.OPERATOR);
        } else {
            persons.put(ReceiverRuleDTO.OPERATOR, List.of(context.operatorId()));
        }
        return sysMessageSceneAssembler.toBasis(context, persons);
    }

    /**
     * 调用扩展接收人提供者
     *
     * @param call 当前规则
     * @return {@link Collection} 用户 ID；提供者已不存在时记录原因并返回空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private Collection<Long> listCustomUsers(MessageReceiverRuleCall call) {
        String code = call.rule().base();
        MessageReceiverProvider provider = messageSceneRegistry
            .findReceiverProvider(call.definition().code(), code).orElse(null);
        if (provider == null) {
            return call.skip("message.receiver.provider.missing", code);
        }
        return CollectionUtils.copyNonNullList(provider.listUserIds(call.context()));
    }

    /**
     * 转换固定外部地址，同一地址只保留一次
     *
     * @param dto      规则
     * @param position 规则序号
     * @param stored   已保存的地址，键为地址标识
     * @return {@link List} 地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<MessageReceiverRule.ExternalAddress> toAddresses(SysMessageReceiverRuleDTO dto, int position,
                                                                  Map<String, MessageReceiverRule.ExternalAddress> stored) {
        if (dto.addresses() == null) {
            return List.of();
        }

        // 已保存地址沿用原密文，新地址校验后加密，按规范化地址去重
        Map<String, MessageReceiverRule.ExternalAddress> result = new LinkedHashMap<>();
        for (SysMessageReceiverRuleDTO.ExternalAddress item : dto.addresses()) {
            MessageReceiverRule.ExternalAddress existing = item.id() == null ? null : stored.get(item.id());
            String plain = existing == null ? item.address() : messageAddressCipher.decrypt(existing.cipher());
            MessageAddress address = MessageAddress.of(dto.channel(), plain);
            if (address == null) {
                throw BizException.i18n("message.rule.address.invalid", position,
                    MessageDisplayNames.channel(dto.channel()));
            }

            result.computeIfAbsent(address.key(), _ -> Objects.requireNonNullElseGet(existing,
                () -> new MessageReceiverRule.ExternalAddress(UuidUtils.uuid(),
                    messageAddressCipher.encrypt(address.value()), address.mask())));
        }

        return List.copyOf(result.values());
    }

    /**
     * 规则是否按外部地址计算；类型缺失的规则也走这里，记为不支持
     *
     * @param rule 规则
     * @return {@code boolean} 外部联系人或固定外部地址时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static boolean isAddressRule(MessageReceiverRule rule) {
        return rule.type() == null || rule.type() == ReceiverRuleType.CONTACT || rule.type() == ReceiverRuleType.EXTERNAL;
    }

    /**
     * 模拟联系人转发送参数
     *
     * @param contact 模拟联系人
     * @return {@link MessageSendCommandDTO.Contact} 联系人
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static MessageSendCommandDTO.Contact toContact(SysMessageReceiverPreviewDTO.Contact contact) {
        return contact == null ? MessageSendCommandDTO.Contact.builder().build()
            : MessageSendCommandDTO.Contact.of(contact.name(), contact.email(), contact.phone());
    }

    /**
     * 预览列表中的用户名称
     *
     * @param user 用户
     * @return {@link String} 名称；用户不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static String userName(SysUserVO user) {
        return user == null ? null
            : MessageDisplayNames.user(user.getRealName(), user.getNickname(), user.getAccount());
    }

    /**
     * 翻译问题参数中的渠道和名称，其余参数原样保留
     *
     * @param args 问题参数
     * @return {@link Object} 数组，用于 i18n 格式化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static Object[] translateArgs(List<Object> args) {
        return args.stream().map(arg -> switch (arg) {
            case MessageChannel channel -> MessageDisplayNames.channel(channel);
            case MessageReceiverIssue.Label label -> I18nUtils.getMessage(label.key());
            default -> arg;
        }).toArray();
    }
}
