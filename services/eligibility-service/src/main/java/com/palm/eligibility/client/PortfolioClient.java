package com.palm.eligibility.client;

import com.palm.eligibility.client.dto.PortfolioDtos.Asset;
import com.palm.eligibility.client.dto.PortfolioDtos.CashBalance;
import com.palm.eligibility.client.dto.PortfolioDtos.Position;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

/** HTTP client of the EsPortfolio service. */
@Component
public class PortfolioClient {

    static final String SERVICE = "EsPortfolio";
    private final RestClient rest;

    public PortfolioClient(@Qualifier("portfolioRestClient") RestClient rest) {
        this.rest = rest;
    }

    public Optional<Asset> findAsset(String code) {
        try {
            return Optional.ofNullable(RemoteCalls.call(SERVICE, rest,
                    c -> c.get().uri("/api/portfolio/assets/{code}", code).retrieve().body(Asset.class)));
        } catch (RemoteServiceException e) {
            if (e.isNotFound()) return Optional.empty();
            throw e;
        }
    }

    public List<Position> positions(Long accountId) {
        List<Position> list = RemoteCalls.call(SERVICE, rest, c -> c.get()
                .uri("/api/portfolio/accounts/{id}/positions", accountId)
                .retrieve().body(new ParameterizedTypeReference<List<Position>>() { }));
        return list == null ? List.of() : list;
    }

    public List<CashBalance> cash(Long accountId) {
        List<CashBalance> list = RemoteCalls.call(SERVICE, rest, c -> c.get()
                .uri("/api/portfolio/accounts/{id}/cash", accountId)
                .retrieve().body(new ParameterizedTypeReference<List<CashBalance>>() { }));
        return list == null ? List.of() : list;
    }

}
