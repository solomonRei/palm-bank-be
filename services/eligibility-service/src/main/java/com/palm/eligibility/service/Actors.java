package com.palm.eligibility.service;

import com.palm.domain.model.TransferRequest;
import com.palm.eligibility.client.IamClient;
import com.palm.eligibility.client.RemoteServiceException;
import com.palm.eligibility.client.dto.IamDtos.User;
import com.palm.messaging.trace.TraceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

/**
 * Resolves who acts: {@code X-User} (+ {@code X-Impersonate}, checked against IAM) from the trace context,
 * else the user named in the request body (older clients, scripts). While impersonating, the impersonated
 * user's rights apply and the real user is remembered for the audit trail.
 */
@Component
@RequiredArgsConstructor
public class Actors {

    public static final String HO = "HO";
    public static final String FA = "FA";
    public static final String CLIENT = "CLIENT";

    /**
     * @param username       effective user (whose rights apply)
     * @param impersonatedBy real user when impersonating, else null
     * @param user           IAM record of the effective user, null when IAM does not know it (legacy callers)
     */
    public record Actor(String username, String impersonatedBy, User user) {

        public boolean has(String role) {
            return user != null && user.has(role);
        }

        /** "fa-anna" or "fa-anna (impersonated by ho-helen)" for audit texts. */
        public String describe() {
            return impersonatedBy == null ? username : username + " (impersonated by " + impersonatedBy + ")";
        }

        /** True when this actor is, or acts through, the given user. */
        public boolean involves(String name) {
            return name != null && (name.equalsIgnoreCase(username) || name.equalsIgnoreCase(impersonatedBy));
        }
    }

    private final IamClient iam;

    public Actor resolve(String bodyUser) {
        String real = TraceContext.user();
        if (real != null) {
            String target = TraceContext.impersonate();
            if (target != null && !target.equals(real)) {
                try {
                    iam.checkImpersonation(real, target);
                } catch (RemoteServiceException e) {
                    if (e.getStatus() == 403 || e.isNotFound()) {
                        throw new ServiceException(403, "IMPERSONATION_DENIED",
                                "'" + real + "' may not impersonate '" + target + "'");
                    }
                    throw e;
                }
                return new Actor(target, real, known(target));
            }
            return new Actor(real, null, known(real));
        }
        String name = bodyUser == null || bodyUser.isBlank() ? TransferRequest.DEFAULT_OPERATOR : bodyUser.trim();
        return new Actor(name, null, iam.findUser(name).orElse(null));
    }

    /** A user named in X-User / X-Impersonate must exist and be active in IAM. */
    private User known(String username) {
        User u = iam.findUser(username).orElse(null);
        if (u == null || !u.active()) {
            throw new ServiceException(403, "USER_NOT_ALLOWED", "User '" + username + "' is unknown or inactive in IAM");
        }
        return u;
    }

    /** 403 {@code code} unless the effective user is an active Home Office user. */
    public Actor requireHo(String bodyUser, String code) {
        Actor a = resolve(bodyUser);
        if (!a.has(HO)) {
            throw new ServiceException(403, code, "User '" + a.username() + "' is not an active Home Office (HO) user");
        }
        return a;
    }

    /** Accounts the actor may work with; null = all (HO, or a legacy caller unknown to IAM). */
    public Set<Long> visibleAccounts(Actor a) {
        if (a.user() == null || a.has(HO)) {
            return null;
        }
        return new HashSet<>(iam.visibleAccounts(a.username()));
    }

    public void requireAccess(Actor a, Long accountId) {
        Set<Long> visible = visibleAccounts(a);
        if (visible != null && accountId != null && !visible.contains(accountId)) {
            throw new ServiceException(403, "ACCOUNT_ACCESS_DENIED",
                    "User '" + a.username() + "' has no access to account " + accountId);
        }
    }
}
