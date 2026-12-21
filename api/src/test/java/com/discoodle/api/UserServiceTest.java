package com.discoodle.api;
import com.discoodle.api.model.User;
import com.discoodle.api.repository.FriendshipsRepository;
import com.discoodle.api.repository.UserRepository;
import com.discoodle.api.service.RoomService;
import com.discoodle.api.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UserServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private RoomService roomService;
    @Mock private FriendshipsRepository friendshipsRepository;

    @InjectMocks private UserService userService;

    @Test
    void deleteUser_returnTrueWhenUserHasBeenDeleted() {
        Long user_id = 667L;

        when(userRepository.findById(user_id)).thenReturn(Optional.of(new User()));

        boolean res = userService.deleteUser(user_id);

        assertTrue(res);
        verify(userRepository).deleteById(user_id);
    }

    @Test
    void getFriendList_whenUserExistsAndHasFriends() {
        Long user_id = 776L;
        Long friend_id = 775L;
        User friendMock = mock(User.class);

        when(userRepository.existsById(user_id)).thenReturn(true);
        when(userRepository.getFriendListForReceiver(user_id)).thenReturn(new ArrayList<>());
        when(userRepository.getFriendListForSender(user_id)).thenReturn(new ArrayList<>(List.of(friend_id)));
        when(userRepository.existsById(friend_id)).thenReturn(true);
        when(userRepository.findById(friend_id)).thenReturn(Optional.of(friendMock));

        List<User> testList = userService.getFriendList(user_id);

        assertEquals(List.of(friendMock), testList);
    }
}
