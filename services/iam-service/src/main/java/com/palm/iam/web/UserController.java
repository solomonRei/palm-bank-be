package com.palm.iam.web;

import com.palm.iam.service.UserService;
import com.palm.iam.web.dto.UserResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Users", description = "HO (Home Office), FA (Financial Advisor, under an HO) and CLIENT users; impersonation")
@RestController
@RequestMapping("/api/iam/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    public List<UserResponse> list() {
        return userService.list();
    }

    @GetMapping("/{username}")
    public UserResponse get(@PathVariable String username) {
        return userService.get(username);
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "Users this user may impersonate (HO: any FA/CLIENT; FA: own clients)")
    @GetMapping("/{username}/impersonable")
    public List<UserResponse> impersonable(@PathVariable String username) {
        return userService.impersonable(username);
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "200 if username may impersonate target, else 403 IMPERSONATION_DENIED")
    @GetMapping("/{username}/impersonation/{target}")
    public com.palm.iam.web.dto.ImpersonationResponse impersonation(@PathVariable String username, @PathVariable String target) {
        return userService.impersonation(username, target);
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "Ids of the accounts this user may see")
    @GetMapping("/{username}/accounts")
    public List<Long> accounts(@PathVariable String username) {
        return userService.accounts(username);
    }
}
