package com.palm.iam.service;

import com.palm.iam.entity.UserEntity;
import com.palm.iam.model.Role;
import com.palm.iam.repository.AccountRepository;
import com.palm.iam.repository.UserRepository;
import com.palm.iam.web.error.IamException;
import com.palm.messaging.trace.TraceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Who is calling and what they may see.
 * <ul>
 *   <li>HO may impersonate any active FA or CLIENT; an FA only CLIENTs that own an account the FA advises;
 *       a CLIENT nobody.</li>
 *   <li>While impersonating, the <em>effective</em> user is the impersonated one: their rights apply.
 *       The real user is kept for the audit trail.</li>
 *   <li>Visibility: HO all accounts, FA advised accounts, CLIENT accounts their party owns.</li>
 * </ul>
 * Calls without {@code X-User} (scripts, service jobs) are not restricted.
 */
@Service
@RequiredArgsConstructor
public class AccessService {

    /** Real user, effective user (same unless impersonating). */
    public record Actor(UserEntity real, UserEntity effective) {
        public boolean impersonating() {
            return !real.getUsername().equals(effective.getUsername());
        }

        public String username() {
            return effective.getUsername();
        }

        /** "ho-helen" or "ho-helen as client-a". */
        public String describe() {
            return impersonating() ? real.getUsername() + " as " + effective.getUsername() : real.getUsername();
        }
    }

    private final UserRepository users;
    private final AccountRepository accounts;

    /** The caller from the trace headers, or empty for calls without {@code X-User}. */
    @Transactional(readOnly = true)
    public Optional<Actor> current() {
        String user = TraceContext.user();
        if (user == null) {
            return Optional.empty();
        }
        UserEntity real = activeUser(user);
        String target = TraceContext.impersonate();
        if (target == null || target.equals(user)) {
            return Optional.of(new Actor(real, real));
        }
        UserEntity effective = users.findById(target).orElseThrow(() -> denied(user, target, "unknown user"));
        String why = whyNot(real, effective);
        if (why != null) {
            throw denied(user, target, why);
        }
        return Optional.of(new Actor(real, effective));
    }

    /** Effective user from the headers, else the body field (older clients), else empty. */
    @Transactional(readOnly = true)
    public Optional<UserEntity> effectiveOr(String fallbackUsername) {
        Optional<Actor> actor = current();
        if (actor.isPresent()) {
            return Optional.of(actor.get().effective());
        }
        return fallbackUsername == null || fallbackUsername.isBlank() ? Optional.empty()
                : users.findById(fallbackUsername.trim());
    }

    /** 403 HO_REQUIRED unless the effective user is an active Home Office user. */
    @Transactional(readOnly = true)
    public UserEntity requireHo(String fallbackUsername) {
        UserEntity u = effectiveOr(fallbackUsername).orElse(null);
        if (u == null || !u.has(Role.HO)) {
            throw new IamException(HttpStatus.FORBIDDEN, "HO_REQUIRED", "User '"
                    + (u == null ? fallbackUsername : u.getUsername()) + "' is not an active Home Office (HO) user");
        }
        return u;
    }

    /** Null when the reason is fine, else why {@code actor} may not impersonate {@code target}. */
    @Transactional(readOnly = true)
    public String whyNot(UserEntity actor, UserEntity target) {
        if (!actor.isActive()) return "impersonator is inactive";
        if (!target.isActive()) return "target user is inactive";
        if (actor.getUsername().equals(target.getUsername())) return "cannot impersonate yourself";
        if (target.getRoles().contains(Role.HO)) return "Home Office users cannot be impersonated";
        if (actor.has(Role.HO)) return null;
        if (actor.has(Role.FA) && target.getRoles().contains(Role.CLIENT) && target.getPartyId() != null
                && accounts.partyIdsAdvisedBy(actor.getUsername()).contains(target.getPartyId())) {
            return null;
        }
        if (actor.has(Role.FA)) return "an advisor may only impersonate clients of accounts they advise";
        return "only HO and FA users may impersonate";
    }

    @Transactional(readOnly = true)
    public List<UserEntity> impersonable(String username) {
        UserEntity actor = activeUser(username);
        return users.findAll().stream().filter(t -> whyNot(actor, t) == null)
                .sorted((a, b) -> a.getUsername().compareTo(b.getUsername())).toList();
    }

    /** Account ids the user may see; null means all (HO, or no user). */
    @Transactional(readOnly = true)
    public Set<Long> visibleAccounts(UserEntity u) {
        if (u == null || u.has(Role.HO)) {
            return null;
        }
        Set<Long> ids = new HashSet<>();
        if (u.has(Role.FA)) ids.addAll(accounts.idsAdvisedBy(u.getUsername()));
        if (u.has(Role.CLIENT) && u.getPartyId() != null) ids.addAll(accounts.idsOwnedByParty(u.getPartyId()));
        return ids;
    }

    /** For the current caller: null = unrestricted. */
    @Transactional(readOnly = true)
    public Set<Long> visibleAccountsOfCaller() {
        return current().map(a -> visibleAccounts(a.effective())).orElse(null);
    }

    public UserEntity activeUser(String username) {
        UserEntity u = users.findById(username).orElseThrow(() ->
                IamException.notFound("USER_NOT_FOUND", "User " + username + " not found"));
        if (!u.isActive()) {
            throw new IamException(HttpStatus.FORBIDDEN, "USER_INACTIVE", "User '" + username + "' is inactive");
        }
        return u;
    }

    private static IamException denied(String actor, String target, String why) {
        return new IamException(HttpStatus.FORBIDDEN, "IMPERSONATION_DENIED",
                "'" + actor + "' may not impersonate '" + target + "': " + why);
    }
}
