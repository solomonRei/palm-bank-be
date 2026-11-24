package com.palm.iam.service;

import com.palm.iam.entity.UserEntity;
import com.palm.iam.repository.UserRepository;
import com.palm.iam.web.dto.ImpersonationResponse;
import com.palm.iam.web.dto.UserResponse;
import com.palm.iam.web.error.IamException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository users;
    private final AccessService access;
    private final com.palm.iam.repository.AccountRepository accounts;
    private final IamMapper mapper;

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return users.findAll(Sort.by("username")).stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse get(String username) {
        return mapper.toResponse(load(username));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> impersonable(String username) {
        return access.impersonable(username).stream().map(mapper::toResponse).toList();
    }

    /** 200 when allowed, 403 IMPERSONATION_DENIED otherwise; other services call this before honouring X-Impersonate. */
    @Transactional(readOnly = true)
    public ImpersonationResponse impersonation(String username, String target) {
        UserEntity actor = load(username);
        UserEntity t = load(target);
        String why = access.whyNot(actor, t);
        if (why != null) {
            throw new IamException(HttpStatus.FORBIDDEN, "IMPERSONATION_DENIED",
                    "'" + username + "' may not impersonate '" + target + "': " + why);
        }
        return new ImpersonationResponse(username, target, true);
    }

    @Transactional(readOnly = true)
    public List<Long> accounts(String username) {
        Set<Long> visible = access.visibleAccounts(load(username));
        return visible == null ? accounts.findAll(Sort.by("id")).stream().map(a -> a.getId()).toList()
                : visible.stream().sorted().toList();
    }

    private UserEntity load(String username) {
        return users.findById(username)
                .orElseThrow(() -> IamException.notFound("USER_NOT_FOUND", "User " + username + " not found"));
    }
}
