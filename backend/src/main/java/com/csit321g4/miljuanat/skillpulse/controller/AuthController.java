package com.csit321g4.miljuanat.skillpulse.controller;

import com.csit321g4.miljuanat.skillpulse.dto.AuthDtos.*;
import com.csit321g4.miljuanat.skillpulse.dto.UserDtos.UserResponse;
import com.csit321g4.miljuanat.skillpulse.service.AuthGuard;
import com.csit321g4.miljuanat.skillpulse.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthGuard guard;

    public AuthController(AuthService authService, AuthGuard guard) {
        this.authService = authService;
        this.guard = guard;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    @PostMapping("/forgot-password/verify")
    public MessageResponse verifyForgotPasswordEmail(@Valid @RequestBody ForgotPasswordVerifyRequest req) {
        return authService.verifyResetEmail(req);
    }

    @PostMapping("/forgot-password/reset")
    public MessageResponse resetForgottenPassword(@Valid @RequestBody ForgotPasswordResetRequest req) {
        return authService.resetPassword(req);
    }

    @PostMapping("/change-password")
    public MessageResponse changePassword(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @Valid @RequestBody ChangePasswordRequest req) {
        return authService.changePassword(guard.require(auth), req);
    }
}
