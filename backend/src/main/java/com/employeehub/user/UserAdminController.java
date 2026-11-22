package com.employeehub.user;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class UserAdminController {
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    public UserAdminController(AppUserRepository users, PasswordEncoder passwordEncoder) { this.users = users; this.passwordEncoder = passwordEncoder; }

    @GetMapping
    public List<UserView> list() {
        return users.findAll().stream().map(u -> new UserView(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.isEnabled())).toList();
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserView create(@Valid @RequestBody CreateUser request) {
        if (users.existsByEmailIgnoreCase(request.email())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Email address is already in use");
        AppUser user = new AppUser(request.name().trim(), request.email().trim(), passwordEncoder.encode(request.password()), request.role());
        return view(users.save(user));
    }
    @PutMapping("/{id}/enabled")
    public UserView setEnabled(@PathVariable Long id, @RequestParam boolean enabled, Authentication authentication) {
        AppUser user = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (!enabled && user.getEmail().equalsIgnoreCase(authentication.getName()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot disable your own account");
        user.setEnabled(enabled);
        return view(users.save(user));
    }
    private UserView view(AppUser u) { return new UserView(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.isEnabled()); }
    public record CreateUser(@NotBlank String name, @NotBlank @Email String email, @NotBlank @Size(min = 12) String password, @NotNull AppUser.Role role) {}
    public record UserView(Long id, String name, String email, AppUser.Role role, boolean enabled) {}
}
