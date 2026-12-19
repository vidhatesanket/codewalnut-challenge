package com.codewalnut.searchhub.auth;

import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserAccountRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public LoginResponse login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank())
            throw new InvalidCredentialsException();
        Optional<UserAccount> account = users.findById(username.trim());
        if (account.isEmpty() || !passwordEncoder.matches(password, account.get().passwordHash()))
            throw new InvalidCredentialsException();
        UserAccount user = account.get();
        return new LoginResponse(jwtService.issue(user), user.role());
    }

    public record LoginResponse(String accessToken, String role) {
    }
}
