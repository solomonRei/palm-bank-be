package com.palm.eligibility.client;

import com.palm.eligibility.client.dto.IamDtos.AccountInfo;
import com.palm.eligibility.client.dto.IamDtos.Authorization;
import com.palm.eligibility.client.dto.IamDtos.BankRelationship;
import com.palm.eligibility.client.dto.IamDtos.TransferRefBody;
import com.palm.eligibility.client.dto.IamDtos.User;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** HTTP client of the IAM service. */
@Component
public class IamClient {

    static final String SERVICE = "IAM";
    private final RestClient rest;

    public IamClient(@Qualifier("iamRestClient") RestClient rest) {
        this.rest = rest;
    }

    public Optional<AccountInfo> findAccount(Long id) {
        try {
            return Optional.ofNullable(RemoteCalls.call(SERVICE, rest,
                    c -> c.get().uri("/api/iam/accounts/{id}", id).retrieve().body(AccountInfo.class)));
        } catch (RemoteServiceException e) {
            if (e.isNotFound()) return Optional.empty();
            throw e;
        }
    }

    public List<Authorization> activeAuthorizations(Long accountId, Instant at) {
        List<Authorization> list = RemoteCalls.call(SERVICE, rest, c -> c.get()
                .uri(b -> b.path("/api/iam/accounts/{id}/authorizations").queryParam("activeAt", at.toString()).build(accountId))
                .retrieve().body(new ParameterizedTypeReference<List<Authorization>>() { }));
        return list == null ? List.of() : list;
    }

    public Optional<BankRelationship> findBankRelationship(Long id) {
        try {
            return Optional.ofNullable(RemoteCalls.call(SERVICE, rest,
                    c -> c.get().uri("/api/iam/bank-relationships/{id}", id).retrieve().body(BankRelationship.class)));
        } catch (RemoteServiceException e) {
            if (e.isNotFound()) return Optional.empty();
            throw e;
        }
    }

    public Optional<User> findUser(String username) {
        try {
            return Optional.ofNullable(RemoteCalls.call(SERVICE, rest,
                    c -> c.get().uri("/api/iam/users/{u}", username).retrieve().body(User.class)));
        } catch (RemoteServiceException e) {
            if (e.isNotFound()) return Optional.empty();
            throw e;
        }
    }

    /** All documents of the account, whatever their ADA status. */
    public List<Authorization> authorizations(Long accountId) {
        List<Authorization> list = RemoteCalls.call(SERVICE, rest, c -> c.get()
                .uri("/api/iam/accounts/{id}/authorizations", accountId)
                .retrieve().body(new ParameterizedTypeReference<List<Authorization>>() { }));
        return list == null ? List.of() : list;
    }

    /** Throws {@link RemoteServiceException} with status 403 when {@code user} may not impersonate {@code target}. */
    public void checkImpersonation(String user, String target) {
        RemoteCalls.call(SERVICE, rest, c -> c.get().uri("/api/iam/users/{u}/impersonation/{t}", user, target)
                .retrieve().toBodilessEntity());
    }

    /** Account ids the user may see (HO: all). */
    public List<Long> visibleAccounts(String user) {
        List<Long> list = RemoteCalls.call(SERVICE, rest, c -> c.get().uri("/api/iam/users/{u}/accounts", user)
                .retrieve().body(new ParameterizedTypeReference<List<Long>>() { }));
        return list == null ? List.of() : list;
    }

    public Authorization consume(Long authorizationId, String transferRef) {
        return RemoteCalls.call(SERVICE, rest, c -> c.post().uri("/api/iam/authorizations/{id}/consume", authorizationId)
                .body(new TransferRefBody(transferRef)).retrieve().body(Authorization.class));
    }

    public Authorization release(Long authorizationId, String transferRef) {
        return RemoteCalls.call(SERVICE, rest, c -> c.post().uri("/api/iam/authorizations/{id}/release", authorizationId)
                .body(new TransferRefBody(transferRef)).retrieve().body(Authorization.class));
    }
}
