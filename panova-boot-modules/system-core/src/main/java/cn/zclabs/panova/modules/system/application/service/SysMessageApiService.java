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

import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTemplateOptionDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

/**
 * 供其他模块调用的消息接口，发送的消息写入后由后台准备投递
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@Service
@RequiredArgsConstructor
public class SysMessageApiService implements SysMessageApi {

    private final SysMessageDeliveryService sysMessageDeliveryService;
    private final SysMessageService sysMessageService;
    private final SysMessageTemplateService sysMessageTemplateService;

    @Override
    public Long send(MessageSendCommandDTO command) {
        return sysMessageService.send(command);
    }

    @Override
    public List<MessageTemplateOptionDTO> listTemplateOptions(String sceneCode) {
        return sysMessageTemplateService.listSceneTemplateOptions(sceneCode);
    }

    @Override
    public void readByBizKeyPrefix(String sceneCode, String bizKeyPrefix, Collection<Long> userIds) {
        sysMessageDeliveryService.updateInboxReadByBizKeyPrefix(sceneCode, bizKeyPrefix, userIds);
    }
}
