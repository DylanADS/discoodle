package com.discoodle.api;

import com.discoodle.api.model.Roles;
import com.discoodle.api.repository.RolesRepository;
import com.discoodle.api.service.GroupsService;
import com.discoodle.api.model.Groups;
import com.discoodle.api.repository.GroupsRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GroupsServiceTest {

    @Mock private GroupsRepository groupsRepository;
    @Mock private RolesRepository rolesRepository;

    @InjectMocks private GroupsService groupsService;

    @Test
    void constructorIsCorrect() {
        var group = new Groups(10L, 1, "General", "Test", Groups.TypeOfGroup.COURSE, "tokenTest");

        assertAll(
                () -> assertEquals(10L, group.getParent_id()),
                () -> assertEquals(1, group.getDepth()),
                () -> assertEquals("General", group.getName()),
                () -> assertEquals("Test", group.getDescription()),
                () -> assertEquals(Groups.TypeOfGroup.COURSE, group.getType()),
                () -> assertEquals("tokenTest", group.getToken())
        );
    }

    @Test
    void deleteRole_returnsTrue_whenRoleExistsWithoutUsers() {
        Long roleId = 42L;
        Roles roleMock = mock(Roles.class);

        when(roleMock.getUsers()).thenReturn(List.of());
        when(rolesRepository.findById(roleId)).thenReturn(Optional.of(roleMock));

        Boolean result = groupsService.deleteRole(roleId);

        assertTrue(result);
        verify(rolesRepository).deleteById(roleId);
    }

    @Test
    void deleteGroup_deletesGroupAndParentLink_whenGroupExists() {
        Long group_id = 43L;
        Long parent_id = 15L;

        Groups groupMock = mock(Groups.class);
        when(groupMock.getParent_id()).thenReturn(parent_id);

        when(groupsRepository.existsById(group_id)).thenReturn(true);
        when(groupsRepository.findGroupsByID(group_id)).thenReturn(Optional.of(groupMock));

        groupsService.deleteGroupByID(group_id);
        verify(groupsRepository).deleteLinkGroupsToGroup(parent_id, group_id);
        verify(groupsRepository).deleteById(group_id);
    }
}
