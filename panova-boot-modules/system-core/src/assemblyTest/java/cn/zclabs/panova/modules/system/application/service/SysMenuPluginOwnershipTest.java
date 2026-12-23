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

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.application.assembler.SysAuthMenuTreeAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysAuthMenuTreeAssemblerImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuAssemblerImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuTreeAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuTreeAssemblerImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantMenuAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantMenuAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantMenuRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMenuDO;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/**
 * 验证菜单 pluginId 贯穿 DTO、领域实体、DO、VO、导航树及 Mapper 查询列
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class SysMenuPluginOwnershipTest {

    /**
     * 菜单管理对象转换器
     */
    private final SysMenuAssembler menuAssembler = new SysMenuAssemblerImpl();

    /**
     * 菜单树节点转换器
     */
    private final SysMenuTreeAssembler menuTreeAssembler = new SysMenuTreeAssemblerImpl();

    /**
     * 认证导航树转换器
     */
    private final SysAuthMenuTreeAssembler authMenuTreeAssembler = new SysAuthMenuTreeAssemblerImpl();

    /**
     * 租户菜单转换器
     */
    private final SysTenantMenuAssembler tenantMenuAssembler = new SysTenantMenuAssemblerImpl();

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private OperationLogRecorder operationLog;

    @Mock
    private SysMenuRepository sysMenuRepository;

    @Mock
    private SysRoleMenuRepository sysRoleMenuRepository;

    @Mock
    private SysTenantMenuRepository sysTenantMenuRepository;

    @Mock
    private SysRoleService sysRoleService;

    @Mock
    private RoleAssignGuard roleAssignGuard;

    @Mock
    private SessionRevocationManager sessionRevocationManager;

    @Mock
    private UserContextCache userContextCache;

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void updateDistinguishesOmittedOwnerFromExplicitNull() throws Exception {
        var json = JsonMapper.builder().build();
        assertThat(json.readValue("{}", SysMenuUpdateDTO.class).getPluginId()).isNull();
        assertThat(json.readValue("{\"pluginId\":null}", SysMenuUpdateDTO.class).getPluginId()).isEmpty();
    }

    @Test
    void assemblerMapperAndDoSupportSettingAndClearingPluginId() throws Exception {
        SysMenuCreateDTO createDTO = new SysMenuCreateDTO();
        createDTO.setName("审批中心");
        createDTO.setType(MenuType.MENU.getCode());
        createDTO.setPluginId("workflow");
        createDTO.setDomains(List.of(WorkspaceType.PLATFORM.getCode(), WorkspaceType.TENANT.getCode()));

        SysMenu entity = menuAssembler.toCreateEntity(createDTO);
        SysMenuDO dataObject = menuAssembler.toDO(entity);
        SysMenuVO vo = menuAssembler.toVO(dataObject);

        assertThat(entity.getPluginId()).isEqualTo("workflow");
        assertThat(dataObject.getPluginId()).isEqualTo("workflow");
        assertThat(vo.getPluginId()).isEqualTo("workflow");
        assertThat(menuTreeAssembler.toTreeNode(vo).getPluginId()).isEqualTo("workflow");
        assertThat(authMenuTreeAssembler.toTreeNode(vo).getPluginId()).isEqualTo("workflow");

        Field pluginIdField = SysMenuDO.class.getDeclaredField("pluginId");
        TableField annotation = pluginIdField.getAnnotation(TableField.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.updateStrategy()).isEqualTo(FieldStrategy.ALWAYS);

        String mapperXml = Files.readString(
            Path.of("../panova-boot-modules/system-core/src/main/resources/mapper/system/SysMenuMapper.xml"));
        assertThat(mapperXml).contains("m.plugin_id");
    }

    @Test
    void serviceNormalizesPluginIdOnCreateUpdateAndKeepsItInNavMenuTree() {
        SysMenuService service = new SysMenuService(
            authMenuTreeAssembler,
            menuAssembler,
            menuTreeAssembler,
            tenantMenuAssembler,
            operationLog,
            sysMenuRepository,
            sysRoleMenuRepository,
            sysTenantMenuRepository,
            sysRoleService,
            roleAssignGuard,
            sessionRevocationManager,
            userContextCache);

        WorkspaceTestSupport.enter(null);
        when(sysMenuRepository.update(any())).thenReturn(true);

        SysMenuCreateDTO createDTO = new SysMenuCreateDTO();
        createDTO.setName("数据分析");
        createDTO.setType(MenuType.MENU.getCode());
        createDTO.setPluginId("  analytics  ");
        createDTO.setDomains(List.of(WorkspaceType.PLATFORM.getCode()));
        service.create(createDTO);

        ArgumentCaptor<SysMenu> savedCaptor = ArgumentCaptor.forClass(SysMenu.class);
        verify(sysMenuRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getPluginId()).isEqualTo("analytics");

        SysMenuUpdateDTO clearToHostDTO = new SysMenuUpdateDTO();
        clearToHostDTO.setId(100L);
        clearToHostDTO.setVersion(1);
        clearToHostDTO.setParentId(0L);
        clearToHostDTO.setName("核心页面");
        clearToHostDTO.setType(MenuType.MENU.getCode());
        clearToHostDTO.setPluginId("   ");
        clearToHostDTO.setDomains(List.of(WorkspaceType.PLATFORM.getCode()));
        service.update(clearToHostDTO);

        ArgumentCaptor<SysMenu> updatedCaptor = ArgumentCaptor.forClass(SysMenu.class);
        verify(sysMenuRepository).update(updatedCaptor.capture());
        assertThat(updatedCaptor.getValue().getPluginId()).isNull();

        // 老客户端只提交新名称，未提交的归属仍为 workflow
        SysMenuUpdateDTO rename = new SysMenuUpdateDTO();
        rename.setId(100L);
        rename.setVersion(2);
        rename.setParentId(0L);
        rename.setName("新名称");
        rename.setType(MenuType.MENU.getCode());
        rename.setDomains(List.of(WorkspaceType.PLATFORM.getCode()));
        SysMenu existing = new SysMenu();
        existing.setPluginId("workflow");
        when(sysMenuRepository.findById(100L)).thenReturn(existing);
        service.update(rename);
        verify(sysMenuRepository, times(2)).update(updatedCaptor.capture());
        assertThat(updatedCaptor.getValue().getPluginId()).isEqualTo("workflow");

        List<SysAuthMenuTreeVO> navTree = service.buildNavMenuTree(List.of(
            SysMenuVO.builder()
                .id(10L)
                .parentId(0L)
                .name("公共目录")
                .type(MenuType.DIRECTORY.getCode())
                .sort(1)
                .build(),
            SysMenuVO.builder()
                .id(11L)
                .parentId(10L)
                .name("审批中心")
                .type(MenuType.MENU.getCode())
                .component("workflow/center/index")
                .pluginId("workflow")
                .sort(2)
                .build()));

        assertThat(navTree).hasSize(1);
        assertThat(navTree.getFirst().getPluginId()).isNull();
        assertThat(navTree.getFirst().getChildren()).hasSize(1);
        assertThat(navTree.getFirst().getChildren().getFirst().getPluginId()).isEqualTo("workflow");
    }
}
