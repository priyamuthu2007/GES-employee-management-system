package com.employeehub.auth;

import com.employeehub.security.JwtService;
import com.employeehub.security.LoginAttemptService;
import com.employeehub.user.AppUser;
import com.employeehub.user.AppUserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthenticationManager authenticationManager;
    private final AppUserRepository users;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttempts;
    public AuthController(AuthenticationManager authenticationManager, AppUserRepository users, JwtService jwtService,
                          LoginAttemptService loginAttempts) {
        this.authenticationManager = authenticationManager;
        this.users = users;
        this.jwtService = jwtService;
        this.loginAttempts = loginAttempts;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String remoteAddress = servletRequest.getRemoteAddr();
        long retryAfter = loginAttempts.beginAttempt(request.email(), remoteAddress);
        if (retryAfter > 0) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts. Try again later.");
        }
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        } catch (org.springframework.security.core.AuthenticationException ex) {
            loginAttempts.recordFailure(request.email(), remoteAddress);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        AppUser user = users.findByEmailIgnoreCase(request.email()).orElseThrow();
        loginAttempts.recordSuccess(request.email(), remoteAddress);
        return new LoginResponse(jwtService.issue(user), new UserView(user.getId(), user.getName(), user.getEmail(), user.getRole().name()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(Authentication authentication) {
        AppUser user = users.findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required"));
        user.setTokenVersion(user.getTokenVersion() + 1);
        users.save(user);
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record LoginResponse(String token, UserView user) {}
    public record UserView(Long id, String name, String email, String role) {}
}
