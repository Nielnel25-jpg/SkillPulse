package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.entity.User;
import com.csit321g4.miljuanat.skillpulse.enums.Role;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.UserRepository;
import java.util.Arrays;
import org.springframework.stereotype.Component;

/**
 * Resolves the caller from the Authorization header using HMAC-signed tokens and enforces roles.
 */
@Component
public class AuthGuard {

    private final UserRepository users;
    private final TokenService tokenService;

    public AuthGuard(UserRepository users, TokenService tokenService) {
        this.users = users;
        this.tokenService = tokenService;
    }

    public User require(String authHeader, Role... allowed) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Missing authorization token");
        }
        long id = tokenService.verifyAndExtractUserId(authHeader.substring(7).trim());
        User user = users.findById(id).orElseThrow(() -> ApiException.unauthorized("Invalid token"));
        if (!user.isActive()) throw ApiException.unauthorized("Account is deactivated");
        if (allowed.length > 0 && Arrays.stream(allowed).noneMatch(r -> r == user.getRole())) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "You do not have access to this resource");
        }
        return user;
    }
}
