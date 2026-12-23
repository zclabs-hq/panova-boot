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

package cn.zclabs.panova.common.context;

import cn.zclabs.panova.common.constants.AuditConstants;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.CollectionUtils;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Builder;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 当前用户信息及会话，由认证入口绑定到 {@link UserContextHolder}
 * 用户信息按 (userId, tenantId) 缓存，登录会话按令牌缓存，运行时由入口用 {@link #withSession(Session)} 合并；
 * 会话不参与 JSON 序列化，用户缓存中不会保存某个令牌的工作区
 *
 * @param userId                    用户 ID
 * @param account                   登录账号
 * @param realName                  真实姓名
 * @param nickname                  昵称
 * @param avatar                    头像地址
 * @param roleIds                   登录时读取的角色 ID 列表，角色变化后需要清理缓存
 * @param roleCodes                 登录时读取的角色编码列表
 * @param orgIds                    登录时读取的所属启用组织 ID 列表，本组织类数据范围按这些组织计算
 * @param primaryOrgId              登录时读取的主组织 ID，无主组织或主组织已停用时为 null
 * @param primaryOrgName            登录时读取的主组织名称，无主组织时为 null
 * @param deptIds                   登录时读取的所属启用部门 ID 列表，本部门类数据范围按这些部门计算
 * @param primaryDeptId             登录时读取的主部门 ID，无主部门或主部门已停用时为 null
 * @param primaryDeptName           登录时读取的主部门名称，无主部门时为 null
 * @param principalDeptIds          当前租户里 {@code principal_flag=1} 且仍有效的负责部门；只给负责部门范围用
 * @param positionIds               登录时读取的所属启用岗位 ID 列表
 * @param primaryPositionIdByDept   登录时读取的各部门主岗位 ID，key 为部门 ID；无主岗位时为空 Map
 * @param primaryPositionNameByDept 登录时读取的各部门主岗位名称，key 为部门 ID；无主岗位时为空 Map
 * @param timeZone                  当前身份生效的地区时区标识，例如 Asia/Shanghai
 * @param passwordChangeRequired    当前用户是否必须先修改密码，为 {@code true} 时登录拦截器只允许读取用户上下文、自助修改密码和退出登录
 * @param session                   当前执行所在的登录会话或工作区；从用户缓存读出时为 {@code null}，由入口合并后再绑定
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Builder(toBuilder = true)
public record UserContext(Long userId, String account, String realName, String nickname, String avatar,
                          List<Long> roleIds, List<String> roleCodes, List<Long> orgIds, Long primaryOrgId,
                          String primaryOrgName, List<Long> deptIds, Long primaryDeptId, String primaryDeptName,
                          List<Long> principalDeptIds, List<Long> positionIds, Map<Long, Long> primaryPositionIdByDept,
                          Map<Long, String> primaryPositionNameByDept, String timeZone, Boolean passwordChangeRequired,
                          @JsonIgnore Session session) {

    /**
     * 空集合按空列表和空映射处理；时区必须由调用方传入，系统上下文使用 {@link TimeZones#DEFAULT_ID}
     */
    public UserContext {
        roleIds = CollectionUtils.copyList(roleIds);
        roleCodes = CollectionUtils.copyList(roleCodes);
        orgIds = CollectionUtils.copyList(orgIds);
        deptIds = CollectionUtils.copyList(deptIds);
        principalDeptIds = CollectionUtils.copyList(principalDeptIds);
        positionIds = CollectionUtils.copyList(positionIds);
        primaryPositionIdByDept = CollectionUtils.copyMap(primaryPositionIdByDept);
        primaryPositionNameByDept = CollectionUtils.copyMap(primaryPositionNameByDept);
        timeZone = Objects.requireNonNull(timeZone, "timeZone");
    }

    /**
     * 更换生效时区，其余身份字段保持不变
     *
     * @param zone 新的时区标识
     * @return {@link UserContext} 带新时区的上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public UserContext withTimeZone(String zone) {
        return toBuilder()
            .timeZone(zone)
            .build();
    }

    /**
     * 判断当前用户是否必须先修改密码
     *
     * @return {@code boolean} 只有标记为 {@code true} 时才要求修改密码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean mustChangePassword() {
        return BooleanUtils.isTrue(passwordChangeRequired);
    }

    /**
     * 换上指定的登录会话或工作区，其余身份字段保持不变
     *
     * @param target 新的会话；为 {@code null} 时表示不带会话
     * @return {@link UserContext} 带新会话的上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public UserContext withSession(Session target) {
        return toBuilder()
            .session(target)
            .build();
    }

    /**
     * 按真实姓名、昵称、账号顺序返回当前用户展示名称
     *
     * @return {@link String} 首个非空白展示名称，全部为空白时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public String displayName() {
        return StringUtils.firstNonBlank(realName, nickname, account);
    }

    /**
     * 创建未登录请求或后台系统任务使用的系统用户信息，默认处于平台会话
     *
     * @return {@link UserContext} 系统用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static UserContext ofSystem() {
        return UserContext.builder()
            .userId(AuditConstants.SYSTEM_USER_ID)
            .account(AuditConstants.SYSTEM_USER_NAME)
            .realName(AuditConstants.SYSTEM_USER_NAME)
            .timeZone(TimeZones.DEFAULT_ID)
            .session(Session.platform())
            .build();
    }

    /**
     * 登录会话按访问令牌单独缓存，包含当前工作区；切换租户时更新租户相关字段，工作区类型在登录期间保持不变
     * 后台任务和开放接口没有登录令牌，只带工作区，组织、部门、岗位和设备类型为空
     *
     * @param contextType       身份类型；{@code null} 时按平台身份处理
     * @param tenantId          当前租户 ID；{@link WorkspaceType#PLATFORM} 时为 {@code null}
     * @param tenantUserId      当前租户成员关系 ID（{@code sys_tenant_user.id}）；平台身份时为 {@code null}
     * @param currentOrgId      当前工作组织 ID；按租户成员独立保存，未设置时为 {@code null}
     * @param currentDeptId     当前工作部门 ID；未设置时为 {@code null}
     * @param currentPositionId 当前工作岗位 ID；未设置时为 {@code null}
     * @param deviceType        访问令牌绑定的 Sa-Token 设备类型；旧缓存或非登录执行为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    @Builder(toBuilder = true)
    public record Session(WorkspaceType contextType, Long tenantId, Long tenantUserId,
                          Long currentOrgId, Long currentDeptId, Long currentPositionId, String deviceType) {

        /**
         * 平台数据的范围标识
         */
        private static final String PLATFORM_SCOPE = "platform";

        /**
         * 租户数据范围标识的前缀
         */
        private static final String TENANT_SCOPE = "tenant";

        /**
         * 会话只能绑定单一工作区，ALL 是资源适用范围，不能作为运行身份
         */
        public Session {
            if (contextType == WorkspaceType.ALL) {
                throw new IllegalArgumentException("登录会话只能使用平台或租户工作区");
            }
        }

        /**
         * 平台身份会话：无租户绑定，租户相关业务按平台范围处理
         *
         * @return {@link Session} 平台会话
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-21
         */
        public static Session platform() {
            return Session.builder()
                .contextType(WorkspaceType.PLATFORM)
                .build();
        }

        /**
         * 租户身份会话：绑定具体租户及该成员在租户内的当前工作组织、部门和岗位
         *
         * @param tenantId          租户 ID（不可为 null）
         * @param tenantUserId      租户成员关系 ID
         * @param currentOrgId      当前工作组织 ID（可为 null）
         * @param currentDeptId     当前工作部门 ID（可为 null）
         * @param currentPositionId 当前工作岗位 ID（可为 null）
         * @return {@link Session} 租户会话
         * @throws IllegalArgumentException 租户 ID 为 null 时抛出
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-21
         */
        public static Session tenant(Long tenantId, Long tenantUserId, Long currentOrgId,
                                     Long currentDeptId, Long currentPositionId) {
            if (tenantId == null) {
                throw new IllegalArgumentException("租户会话必须携带有效的租户 ID");
            }
            return Session.builder()
                .contextType(WorkspaceType.TENANT)
                .tenantId(tenantId)
                .tenantUserId(tenantUserId)
                .currentOrgId(currentOrgId)
                .currentDeptId(currentDeptId)
                .currentPositionId(currentPositionId)
                .build();
        }

        /**
         * 只指定工作区的会话，供后台任务、开放接口和临时切换工作区使用，不带组织、部门和岗位
         *
         * @param tenantId 租户 ID；为 {@code null} 时返回平台会话
         * @return {@link Session} 工作区会话
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-21
         */
        public static Session workspace(Long tenantId) {
            return tenantId == null ? platform() : tenant(tenantId, null, null, null, null);
        }

        /**
         * 补上访问令牌的设备类型，其余字段保持不变
         *
         * @param type Sa-Token 设备类型
         * @return {@link Session} 带设备类型的会话
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-21
         */
        public Session withDeviceType(String type) {
            return toBuilder()
                .deviceType(type)
                .build();
        }

        /**
         * 判断当前会话是否为租户身份且租户 ID 非空
         *
         * @return {@code boolean} true 表示租户身份会话
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-21
         */
        public boolean isTenant() {
            return contextType == WorkspaceType.TENANT && tenantId != null;
        }

        /**
         * 判断当前会话是否按平台身份处理；未设置身份类型时也按平台身份处理
         *
         * @return {@code boolean} true 表示平台身份会话
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-21
         */
        public boolean isPlatform() {
            return !isTenant();
        }

        /**
         * 生成缓存键或存储目录中表示工作区的部分：平台为 {@code platform}，租户为 {@code tenant + 分隔符 + 租户 ID}
         *
         * @param tenantId  租户 ID，平台为 {@code null}
         * @param separator 前缀与租户 ID 之间的分隔符，如缓存键用冒号、存储目录用斜杠
         * @return {@link String} 数据范围段
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-21
         */
        public static String scope(Long tenantId, String separator) {
            return tenantId == null ? PLATFORM_SCOPE : "%s%s%d".formatted(TENANT_SCOPE, separator, tenantId);
        }
    }

}
