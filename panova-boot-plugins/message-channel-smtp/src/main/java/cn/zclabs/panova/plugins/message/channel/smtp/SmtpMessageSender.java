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

package cn.zclabs.panova.plugins.message.channel.smtp;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageDeliveryCommandDTO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageSendResultDTO;
import jakarta.activation.DataHandler;
import jakarta.mail.*;
import jakarta.mail.internet.*;
import jakarta.mail.util.ByteArrayDataSource;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.jetbrains.annotations.PropertyKey;

import java.io.UnsupportedEncodingException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/**
 * 一个 SMTP 账号的发送器，每封邮件单独建立连接
 * <p>
 * 认证失败、地址被拒和服务器回复 5xx 时不再重试；连接失败、传输中断和服务器回复 4xx 时稍后重试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@Slf4j
final class SmtpMessageSender implements MessageSender {

    /**
     * 已校验的连接配置
     */
    private final SmtpMessageChannelConfig config;

    /**
     * 连接测试和投递均使用该校验器检查本次解析结果
     */
    private final SmtpHostGuard hostGuard;

    /**
     * 按账号配置建立的会话，线程安全，多次发送共用
     */
    private final Session session;

    /**
     * 按配置建立会话；不访问服务器
     *
     * @param config    已校验的连接配置
     * @param hostGuard 服务器地址校验
     */
    SmtpMessageSender(SmtpMessageChannelConfig config, SmtpHostGuard hostGuard) {
        this.config = config;
        this.hostGuard = hostGuard;
        this.session = Session.getInstance(properties(config));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    public MessageSendResultDTO send(MessageDeliveryCommandDTO command) {
        // 1. 组装邮件，内容或编码错误直接返回失败
        MimeMessage message;
        try {
            message = build(command);
        } catch (MessagingException | UnsupportedEncodingException ex) {
            return MessageSendResultDTO.failed("message.send.smtp.content");
        }

        // 2. 校验地址并建立连接，认证失败或地址被拒绝时结束投递，连接故障允许重试
        Transport transport;
        try {
            transport = session.getTransport("smtp");
            connect(transport);
        } catch (BizException ex) {
            return MessageSendResultDTO.failed("message.send.smtp.blocked");
        } catch (AuthenticationFailedException ex) {
            return MessageSendResultDTO.failed("message.send.smtp.auth");
        } catch (MessagingException ex) {
            return MessageSendResultDTO.retryable("message.send.smtp.connect");
        }

        // 3. 发送后按服务端响应判断能否重试，并始终关闭连接
        try {
            transport.sendMessage(message, message.getAllRecipients());
            return MessageSendResultDTO.accepted(message.getMessageID());
        } catch (SMTPSendFailedException ex) {
            return rejected(ex.getReturnCode(), "message.send.smtp.rejected");
        } catch (SendFailedException ex) {
            if (ex.getNextException() instanceof SMTPAddressFailedException addressFailed) {
                return rejected(addressFailed.getReturnCode(), "message.send.smtp.address-rejected");
            }
            return MessageSendResultDTO.failed("message.send.smtp.address");
        } catch (MessagingException ex) {
            return MessageSendResultDTO.retryable("message.send.smtp.interrupted");
        } finally {
            closeQuietly(transport);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    public void check() {
        Transport transport = null;
        try {
            transport = session.getTransport("smtp");
            connect(transport);
        } catch (AuthenticationFailedException ex) {
            log.warn("SMTP 连接测试认证失败, host={}:{}", config.host(), config.port(), ex);
            throw BizException.i18n("message.channel.test.auth");
        } catch (MessagingException ex) {
            log.warn("SMTP 连接测试失败, host={}:{}", config.host(), config.port(), ex);
            throw BizException.i18n("message.channel.test.connect");
        } finally {
            closeQuietly(transport);
        }
    }

    /**
     * 连接 SMTP 服务器并按配置认证，建立连接前校验主机的当前解析结果
     *
     * @param transport 传输通道
     * @throws MessagingException 主机无法解析、连接失败或认证失败
     * @throws BizException       地址校验失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private void connect(Transport transport) throws MessagingException {
        String host = config.host();
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException ex) {
            throw new MessagingException("SMTP host unfindable: %s".formatted(host), ex);
        }

        hostGuard.checkAddresses(host, addresses);
        transport.connect(host, config.port(), config.username(), config.password());
    }

    /**
     * 服务器明确回复了错误码：4xx 表示暂时拒绝，可以稍后重试；其余按不再重试处理
     *
     * @param code     SMTP 回复码
     * @param errorKey 错误的 i18n 键，参数为回复码
     * @return {@link MessageSendResultDTO} 可重试或失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static MessageSendResultDTO rejected(int code, @PropertyKey(resourceBundle = "i18n.messages") String errorKey) {
        String codeText = String.valueOf(code);
        return code >= 400 && code < 500 ? MessageSendResultDTO.retryable(errorKey, codeText)
            : MessageSendResultDTO.failed(errorKey, codeText);
    }

    /**
     * 组装邮件
     *
     * @param command 投递命令
     * @return {@link MimeMessage} 邮件
     * @throws MessagingException           邮件格式错误
     * @throws UnsupportedEncodingException 名称编码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private MimeMessage build(MessageDeliveryCommandDTO command) throws MessagingException, UnsupportedEncodingException {
        // 1. 设置发件人、收件人和主题，区分正文内嵌图片与普通附件
        MimeMessage message = new MimeMessage(session);
        String charset = StandardCharsets.UTF_8.name();
        message.setFrom(new InternetAddress(config.fromAddress(), config.fromName(), charset));
        message.setRecipient(MimeMessage.RecipientType.TO,
            new InternetAddress(command.address(), command.receiverName(), charset));
        message.setSubject(command.subject(), charset);
        message.setSentDate(new Date());
        List<MessageDeliveryCommandDTO.Attachment> inline = command.attachments().stream().filter(MessageDeliveryCommandDTO.Attachment::inline).toList();
        List<MessageDeliveryCommandDTO.Attachment> files = command.attachments().stream().filter(file -> !file.inline()).toList();

        // 2. 没有附件或内嵌图片时直接使用 HTML 正文
        if (inline.isEmpty() && files.isEmpty()) {
            message.setText(command.content(), charset, "html");
            return message;
        }

        // 3. 将正文与内嵌图片放在 related 部分，图片通过 Content-ID 引用
        MimeMultipart related = new MimeMultipart("related");
        MimeBodyPart html = new MimeBodyPart();
        html.setText(command.content(), charset, "html");
        related.addBodyPart(html);
        for (MessageDeliveryCommandDTO.Attachment image : inline) {
            MimeBodyPart part = filePart(image);
            part.setContentID("<%s>".formatted(image.contentId()));
            part.setDisposition(Part.INLINE);
            related.addBodyPart(part);
        }
        if (files.isEmpty()) {
            message.setContent(related);
            return message;
        }

        // 4. 有普通附件时再包一层 mixed，正文整体与各附件并列
        MimeMultipart mixed = new MimeMultipart("mixed");
        MimeBodyPart body = new MimeBodyPart();
        body.setContent(related);
        mixed.addBodyPart(body);
        for (MessageDeliveryCommandDTO.Attachment file : files) {
            MimeBodyPart part = filePart(file);
            part.setDisposition(Part.ATTACHMENT);
            mixed.addBodyPart(part);
        }
        message.setContent(mixed);
        return message;
    }

    /**
     * 文件内容和编码后的文件名
     *
     * @param file 附件或内嵌图片
     * @return {@link MimeBodyPart} 邮件片段
     * @throws MessagingException           格式错误
     * @throws UnsupportedEncodingException 文件名编码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static MimeBodyPart filePart(MessageDeliveryCommandDTO.Attachment file) throws MessagingException,
        UnsupportedEncodingException {
        MimeBodyPart part = new MimeBodyPart();
        part.setDataHandler(new DataHandler(new ByteArrayDataSource(file.content(), file.contentType())));
        part.setFileName(MimeUtility.encodeText(file.fileName(), StandardCharsets.UTF_8.name(), null));
        return part;
    }

    /**
     * 会话参数：超时、加密方式和是否登录
     *
     * @param config 连接配置
     * @return {@link Properties} Jakarta Mail 参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static Properties properties(SmtpMessageChannelConfig config) {
        Properties properties = new Properties();
        properties.put("mail.smtp.host", config.host());
        properties.put("mail.smtp.port", String.valueOf(config.port()));
        properties.put("mail.smtp.auth", String.valueOf(config.username() != null));
        properties.put("mail.smtp.connectiontimeout", String.valueOf(TimeUnit.SECONDS.toMillis(config.connectTimeoutSeconds())));
        properties.put("mail.smtp.timeout", String.valueOf(TimeUnit.SECONDS.toMillis(config.readTimeoutSeconds())));
        properties.put("mail.smtp.writetimeout", String.valueOf(TimeUnit.SECONDS.toMillis(config.readTimeoutSeconds())));
        properties.put("mail.mime.charset", StandardCharsets.UTF_8.name());

        // 按账号设置选择加密方式，STARTTLS 不可用时拒绝发送
        switch (config.security()) {
            case SmtpMessageChannelDriver.SECURITY_SSL -> {
                properties.put("mail.smtp.ssl.enable", "true");
                properties.put("mail.smtp.ssl.checkserveridentity", "true");
            }
            case SmtpMessageChannelDriver.SECURITY_STARTTLS -> {
                properties.put("mail.smtp.starttls.enable", "true");
                properties.put("mail.smtp.starttls.required", "true");
                properties.put("mail.smtp.ssl.checkserveridentity", "true");
            }
            default -> log.debug("SMTP 账号未启用加密, host={}", config.host());
        }

        return properties;
    }

    /**
     * 关闭连接；关闭失败不影响已经得到的发送结果
     *
     * @param transport 传输通道，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static void closeQuietly(Transport transport) {
        if (transport == null) {
            return;
        }
        try {
            transport.close();
        } catch (MessagingException ex) {
            log.debug("关闭 SMTP 连接失败", ex);
        }
    }
}
