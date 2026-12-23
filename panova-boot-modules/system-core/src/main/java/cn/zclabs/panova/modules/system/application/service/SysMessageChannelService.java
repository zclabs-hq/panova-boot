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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.infrastructure.security.secret.SecretFormValues;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageChannelAssembler;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelTestDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageChannelUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelDriverVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageChannelVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageChannelRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageChannelRegistry;
import cn.zclabs.panova.plugins.message.channel.api.MessageChannelDriver;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelFieldDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 管理平台邮件、短信账号及连接测试，编码和驱动创建后不可修改
 * 密钥加密保存，留空保持原值；被引用账号不可删除，保存只校验格式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysMessageChannelService extends AbstractService<SysMessageChannel, SysMessageChannelVO,
    SysMessageChannelQueryDTO, SysMessageChannelCreateDTO, SysMessageChannelUpdateDTO, SysMessageChannelRepository> {

    /**
     * 新建账号连接测试时使用的临时编码
     */
    private static final String PROBE_CODE = "connection-test";

    private final SysMessageChannelRepository sysMessageChannelRepository;
    private final SysMessageDeliveryRepository sysMessageDeliveryRepository;
    private final SysMessageSceneRepository sysMessageSceneRepository;
    private final SysMessageTemplateRepository sysMessageTemplateRepository;

    private final SysMessageSceneService sysMessageSceneService;

    private final OperationLogRecorder operationLog;

    private final SysMessageChannelAssembler sysMessageChannelAssembler;

    private final MessageChannelRegistry messageChannelRegistry;

    private final SecretCipher secretCipher;

    @Override
    protected SysMessageChannelRepository repository() {
        return sysMessageChannelRepository;
    }

    @Override
    protected SysMessageChannelAssembler assembler() {
        return sysMessageChannelAssembler;
    }

    /**
     * 已启用的驱动及其配置项
     *
     * @return {@link List} 驱动
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public List<SysMessageChannelDriverVO> listDrivers() {
        WorkspaceContextGuard.assertPlatform();
        return messageChannelRegistry.drivers().stream()
            .map(driver -> sysMessageChannelAssembler.toDriverVO(driver.provider(), driver.channelType(),
                driver.fields()))
            .toList();
    }

    /**
     * 分页查询渠道账号
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 渠道账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    public RPage<SysMessageChannelVO> page(SysMessageChannelQueryDTO queryDTO) {
        WorkspaceContextGuard.assertPlatform();
        return super.page(queryDTO).map(this::withProviderAvailability);
    }

    /**
     * 查询渠道账号详情，不返回密钥内容
     *
     * @param id 账号 ID
     * @return {@link SysMessageChannelVO} 渠道账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    public SysMessageChannelVO getById(Long id) {
        WorkspaceContextGuard.assertPlatform();
        SysMessageChannelVO channel = Optional.ofNullable(super.getById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "message.channel.not-found"));
        return withProviderAvailability(channel);
    }

    /**
     * 新建渠道账号，新账号为启用、非默认
     *
     * @param createDTO 账号信息
     * @return {@link Long} 账号 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    @BizTransactional
    public Long create(SysMessageChannelCreateDTO createDTO) {
        WorkspaceContextGuard.assertPlatform();
        MessageChannelDriver driver = messageChannelRegistry.requireDriver(createDTO.getProvider());
        if (sysMessageChannelRepository.existsAnyByCode(createDTO.getCode())) {
            throw BizException.i18n("message.channel.code.exists", createDTO.getCode());
        }
        SecretFormValues prepared = prepare(driver, createDTO.getConfig(), Map.of(), List.of(), true);
        validate(createDTO.getCode(), driver.provider(), prepared.values());

        SysMessageChannel channel = toCreateEntity(createDTO);
        channel.setChannelType(driver.channelType().name());
        channel.setConfig(JsonUtils.toJson(prepared.plain()));
        channel.setSecretConfig(JsonUtils.toJson(prepared.encrypted()));
        sysMessageChannelRepository.save(channel);
        operationLog.create(channel.getId(), channel.getCode())
            .record("system.operation.channel.create");
        return channel.getId();
    }

    /**
     * 修改名称、配置项、限速和备注；可以轮换同一账号的凭据，修改后的配置在事务提交后对新请求生效
     * 已准备的投递仍使用本账号，结果不确定的投递沿本账号核对
     *
     * @param updateDTO 修改内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    @BizTransactional
    public void update(SysMessageChannelUpdateDTO updateDTO) {
        // 1. 校验平台身份和版本，合并保留的密钥后按驱动要求检查完整配置
        WorkspaceContextGuard.assertPlatform();
        SysMessageChannel channel = requireChannel(updateDTO.getId());
        VersionChecks.assertMatches(channel.getVersion(), updateDTO.getVersion());
        MessageChannelDriver driver = messageChannelRegistry.requireDriver(channel.getProvider());
        SecretFormValues prepared = prepare(driver, updateDTO.getConfig(),
            JsonUtils.toStringMap(channel.getSecretConfig()), updateDTO.getClearedSecrets(), true);
        validate(channel.getCode(), channel.getProvider(), prepared.values());

        // 2. 分别保存普通配置和密文，版本冲突时拒绝更新
        SysMessageChannel changes = toUpdateEntity(updateDTO);
        changes.setConfig(JsonUtils.toJson(prepared.plain()));
        changes.setSecretConfig(JsonUtils.toJson(prepared.encrypted()));
        VersionChecks.assertUpdated(sysMessageChannelRepository.update(changes));

        // 3. 登记提交后的实例缓存清理，并记录本次修改
        String code = channel.getCode();
        AfterCommitAction.run(() -> messageChannelRegistry.evict(code));
        operationLog.update(updateDTO.getId(), channel.getCode())
            .record("system.operation.channel.update");
    }

    /**
     * 启用或停用；停用后不再发送新消息，等待重试的投递在下次发送时记为失败；默认账号不能停用
     * 平台安全场景使用该账号时，停用前检查场景是否仍有符合要求的渠道账号
     *
     * @param id     账号 ID
     * @param status 目标状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @BizTransactional
    public void updateStatus(Long id, Integer status) {
        // 1. 校验平台身份和目标状态，默认账号不能停用
        WorkspaceContextGuard.assertPlatform();
        if (!CommonStatus.isValid(status)) {
            throw BizException.i18n("common.status.invalid");
        }

        SysMessageChannel channel = requireChannel(id);
        if (Objects.equals(channel.getStatus(), status)) {
            return;
        }
        if (channel.defaultAccount() && CommonStatus.DISABLED.matches(status)) {
            throw BizException.i18n("message.channel.default.disable");
        }

        // 同时检查显式绑定该账号和使用同类型默认账号的平台安全场景
        if (CommonStatus.DISABLED.matches(status)) {
            sysMessageSceneService.assertSecurityDeliverableWithout(channel);
        }

        // 2. 写入状态（停用时附加非默认保护，同态不递增），没有更新到记录时拒绝继续
        if (sysMessageChannelRepository.updateStatus(id, status) == 0) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }

        // 3. 提交后清理渠道实例缓存，回滚时仍使用原实例并记录操作日志
        String code = channel.getCode();
        AfterCommitAction.run(() -> messageChannelRegistry.evict(code));
        operationLog.update(id, channel.getCode())
            .record("system.operation.channel.status");
    }

    /**
     * 将此账号设为同类型渠道的默认账号，供场景中未显式绑定账号的渠道使用
     *
     * @param id 账号 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void setDefault(Long id) {
        // 1. 仅平台后台可修改默认账号，新默认账号须启用且已加载对应驱动
        WorkspaceContextGuard.assertPlatform();
        SysMessageChannel channel = requireChannel(id);
        if (channel.defaultAccount()) {
            return;
        }
        if (!channel.enabled() || !messageChannelRegistry.hasDriver(channel.getProvider())) {
            throw BizException.i18n("message.channel.default.unavailable");
        }

        // 2. 在同一事务内清除同类型旧默认标记，并设定新默认账号
        sysMessageChannelRepository.clearDefault(channel.getChannelType());
        if (sysMessageChannelRepository.markDefault(id) == 0) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        operationLog.update(id, channel.getCode())
            .record("system.operation.channel.default");
    }

    /**
     * 删除渠道账号；默认账号，以及被场景配置、模板或投递引用的账号不能删除；编码删除后也不复用
     *
     * @param ids 账号 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @BizTransactional
    @Override
    public void remove(Collection<Long> ids) {
        // 1. 仅平台可删除，先确认全部目标记录都存在
        WorkspaceContextGuard.assertPlatform();
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        List<SysMessageChannel> channels = sysMessageChannelRepository.findByIds(ids);
        if (channels.size() != ids.stream().distinct().count()) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.channel.not-found");
        }

        // 2. 整批检查默认项和引用关系，任一记录不可删除时整批拒绝
        for (SysMessageChannel channel : channels) {
            String code = channel.getCode();
            if (channel.defaultAccount()) {
                throw BizException.i18n("message.channel.default.remove");
            }
            if (sysMessageSceneRepository.existsByChannelCode(code)) {
                throw BizException.i18n("message.channel.referenced.scene", code);
            }
            if (sysMessageTemplateRepository.existsBySmsChannelCode(code)) {
                throw BizException.i18n("message.channel.referenced.template", code);
            }
            if (sysMessageDeliveryRepository.existsByChannelCode(code)) {
                throw BizException.i18n("message.channel.referenced.delivery", code);
            }
        }

        // 3. 批量删除记录，事务提交后再移除缓存实例
        sysMessageChannelRepository.removeByIds(channels.stream().map(SysMessageChannel::getId).toList());
        List<String> codes = channels.stream().map(SysMessageChannel::getCode).toList();
        AfterCommitAction.run(() -> codes.forEach(messageChannelRegistry::evict));
        channels.forEach(channel -> operationLog.delete(channel.getId(), channel.getCode())
            .record("system.operation.channel.remove"));
    }

    /**
     * 测试连接和认证，不发送消息，也不保存本次配置
     *
     * @param testDTO 测试配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public void test(SysMessageChannelTestDTO testDTO) {
        // 1. 检查平台身份，编辑已有渠道账号时读取原驱动和密钥
        WorkspaceContextGuard.assertPlatform();
        String code = PROBE_CODE;
        String provider = testDTO.getProvider();
        Map<String, String> existingSecrets = Map.of();
        if (testDTO.getId() != null) {
            SysMessageChannel channel = requireChannel(testDTO.getId());
            code = channel.getCode();
            provider = channel.getProvider();
            existingSecrets = JsonUtils.toStringMap(channel.getSecretConfig());
        }

        // 2. 合并本次配置与保留的密钥，并按驱动要求校验
        MessageChannelDriver driver = messageChannelRegistry.requireDriver(provider);
        SecretFormValues prepared = prepare(
            driver, testDTO.getConfig(), existingSecrets, testDTO.getClearedSecrets(), false);

        // 3. 创建临时实例执行连接测试，结束后关闭，不保存本次配置
        try (MessageSender sender = messageChannelRegistry.open(code, provider, prepared.values())) {
            sender.check();
        } catch (BizException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("消息渠道连接测试失败, channelCode={}, provider={}", code, provider, ex);
            throw BizException.i18n("message.channel.test.failed");
        }
    }

    /**
     * 按驱动字段合并提交的配置与已保存的密文，规则见 {@link SecretCipher#merge}
     *
     * @param driver          驱动
     * @param submitted       提交的配置
     * @param existingSecrets 已保存的密钥密文
     * @param clearedSecrets  需要清除的密钥
     * @param encrypt         是否加密密钥；连接测试只需要明文
     * @return {@link SecretFormValues} 合并结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private SecretFormValues prepare(MessageChannelDriver driver, Map<String, String> submitted,
                                     Map<String, String> existingSecrets, List<String> clearedSecrets,
                                     boolean encrypt) {
        List<String> keys = driver.fields().stream().map(MessageChannelFieldDTO::key).toList();
        Set<String> secretKeys = driver.fields().stream().filter(MessageChannelFieldDTO::secret)
            .map(MessageChannelFieldDTO::key).collect(Collectors.toSet());
        return secretCipher.merge(keys, secretKeys, submitted, existingSecrets, clearedSecrets, encrypt);
    }

    /**
     * 按完整配置创建一次发送器以校验格式，随即关闭
     *
     * @param code     账号编码
     * @param provider 驱动标识
     * @param values   完整配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private void validate(String code, String provider, Map<String, String> values) {
        try (MessageSender _ = messageChannelRegistry.open(code, provider, values)) {
            log.debug("消息渠道配置校验通过, channelCode={}", code);
        } catch (BizException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("消息渠道配置校验失败, channelCode={}, provider={}", code, provider, ex);
            throw BizException.i18n("message.channel.test.failed");
        }
    }

    /**
     * 读取未删除的渠道账号
     *
     * @param id 账号 ID
     * @return {@link SysMessageChannel} 渠道账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private SysMessageChannel requireChannel(Long id) {
        return Optional.ofNullable(sysMessageChannelRepository.findById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "message.channel.not-found"));
    }

    /**
     * 补充驱动是否已启用
     *
     * @param channel 渠道账号
     * @return {@link SysMessageChannelVO} 补充后的账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private SysMessageChannelVO withProviderAvailability(SysMessageChannelVO channel) {
        channel.setProviderAvailable(messageChannelRegistry.hasDriver(channel.getProvider()));
        return channel;
    }

}
