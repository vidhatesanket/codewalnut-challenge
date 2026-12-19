package com.codewalnut.searchhub.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AuthServiceTest {
    @Test
    void verifiesStoredBcryptHashAndUsesStoredRole() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        JwtService jwt = mock(JwtService.class);
        var encoder = new BCryptPasswordEncoder();
        String hash = encoder.encode("ViewerDemo123!");
        var account = new UserAccount("viewer", hash, "VIEWER");
        when(users.findById("viewer")).thenReturn(Optional.of(account));
        when(jwt.issue(account)).thenReturn("signed-token");

        var response = new AuthService(users, encoder, jwt).login(" viewer ", "ViewerDemo123!");

        assertEquals("signed-token", response.accessToken());
        assertEquals("VIEWER", response.role());
        assertFalse(response.toString().contains(hash));
        verify(jwt).issue(account);
    }

    @Test
    void wrongPasswordAndUnknownUserHaveSameFailureType() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        when(users.findById("viewer")).thenReturn(Optional.of(new UserAccount("viewer", "not-a-hash", "VIEWER")));
        when(users.findById("missing")).thenReturn(Optional.empty());
        var service = new AuthService(users, new BCryptPasswordEncoder(), mock(JwtService.class));
        assertThrows(InvalidCredentialsException.class, () -> service.login("viewer", "wrong"));
        assertThrows(InvalidCredentialsException.class, () -> service.login("missing", "wrong"));
    }
}
