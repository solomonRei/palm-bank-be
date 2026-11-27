package com.palm.portfolio.market;

import com.palm.messaging.Topology;
import com.palm.messaging.outbox.OutboxWriter;
import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetType;
import com.palm.portfolio.repository.AssetRepository;
import com.palm.portfolio.service.PortfolioException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Quotes, daily bars and the end-of-day close. */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarketDataService {

    private final AssetRepository assetRepository;
    private final PriceBarRepository barRepository;
    private final MarketSessionCalculator sessions;
    private final OutboxWriter outbox;
    private final Clock clock;

    @Transactional(readOnly = true)
    public QuoteResponse quote(String code) {
        return toQuote(asset(code));
    }

    /** Quotes for a comma-separated list of codes; all assets when the list is empty. Unknown codes → 404. */
    @Transactional(readOnly = true)
    public List<QuoteResponse> quotes(String codes) {
        if (codes == null || codes.isBlank()) {
            return assetRepository.findAll(Sort.by("code")).stream().map(this::toQuote).toList();
        }
        return Arrays.stream(codes.split(","))
                .map(String::trim)
                .filter(c -> !c.isEmpty())
                .map(c -> c.toUpperCase(Locale.ROOT))
                .distinct()
                .map(c -> toQuote(asset(c)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BarDto> bars(String code, LocalDate from, LocalDate to) {
        asset(code);
        LocalDate end = to == null ? sessions.tradingDate() : to;
        LocalDate start = from == null ? end.minusDays(30) : from;
        if (start.isAfter(end)) {
            throw PortfolioException.badRequest("from must not be after to");
        }
        return barRepository.findByAssetCodeAndBarDateBetweenOrderByBarDate(code, start, end).stream()
                .map(BarDto::from).toList();
    }

    /**
     * Bulk upsert by (code, date). Afterwards the latest stored bar becomes the official close
     * ({@code eodClose/eodDate}) and the one before it {@code previousClose}.
     */
    @Transactional
    public QuoteResponse upsertBars(String code, List<BarDto> bars) {
        AssetEntity asset = asset(code);
        if (asset.getType() == AssetType.CASH) {
            throw PortfolioException.badRequest("Cash " + code + " has no price bars");
        }
        Set<LocalDate> seen = new HashSet<>();
        for (BarDto bar : bars) {
            if (!seen.add(bar.date())) {
                throw PortfolioException.badRequest("Duplicate bar for " + bar.date());
            }
            if (bar.low().compareTo(bar.high()) > 0
                    || bar.close().compareTo(bar.low()) < 0 || bar.close().compareTo(bar.high()) > 0
                    || bar.open().compareTo(bar.low()) < 0 || bar.open().compareTo(bar.high()) > 0) {
                throw PortfolioException.badRequest("Bar " + bar.date() + ": open/close must be within low..high");
            }
        }
        for (BarDto bar : bars) {
            PriceBarEntity entity = barRepository.findByAssetCodeAndBarDate(code, bar.date())
                    .orElseGet(() -> new PriceBarEntity(code, bar.date()));
            entity.setOpen(bar.open());
            entity.setHigh(bar.high());
            entity.setLow(bar.low());
            entity.setClose(bar.close());
            entity.setAdjClose(bar.adjClose() == null ? bar.close() : bar.adjClose());
            entity.setVolume(bar.volume() == null ? 0 : bar.volume());
            barRepository.save(entity);
        }
        barRepository.flush();
        List<PriceBarEntity> latest = barRepository.findTop2ByAssetCodeOrderByBarDateDesc(code);
        if (!latest.isEmpty()) {
            asset.setEodClose(latest.get(0).getClose());
            asset.setEodDate(latest.get(0).getBarDate());
            if (latest.size() > 1) {
                asset.setPreviousClose(latest.get(1).getClose());
            }
        }
        return toQuote(asset);
    }

    /**
     * EOD close for today's New York trading date: {@code eodClose := lastPrice} for every priced security,
     * the day bar is written and {@code market.eod.published} goes to the outbox. Re-running on the same day
     * refreshes the close without shifting {@code previousClose} again.
     */
    @Transactional
    public EodPublished closeDay() {
        LocalDate today = sessions.tradingDate();
        List<EodPublished.Close> closes = new ArrayList<>();
        List<AssetEntity> securities = assetRepository.findAll(Sort.by("code")).stream()
                .filter(a -> a.getType() == AssetType.SECURITY && a.getLastPrice() != null)
                .sorted(Comparator.comparing(AssetEntity::getCode))
                .toList();
        for (AssetEntity a : securities) {
            if (a.getEodClose() != null && a.getEodDate() != null && a.getEodDate().isBefore(today)) {
                a.setPreviousClose(a.getEodClose());
            }
            BigDecimal close = a.getLastPrice();
            PriceBarEntity bar = barRepository.findByAssetCodeAndBarDate(a.getCode(), today).orElseGet(() -> {
                PriceBarEntity created = new PriceBarEntity(a.getCode(), today);
                created.setOpen(a.getPreviousClose() == null ? close : a.getPreviousClose());
                created.setHigh(close);
                created.setLow(close);
                return created;
            });
            bar.setHigh(bar.getHigh().max(close).max(bar.getOpen()));
            bar.setLow(bar.getLow().min(close).min(bar.getOpen()));
            bar.setClose(close);
            bar.setAdjClose(close);
            barRepository.save(bar);
            a.setEodClose(close);
            a.setEodDate(today);
            closes.add(new EodPublished.Close(a.getCode(), close, a.getPreviousClose(), a.getCurrency()));
        }
        EodPublished event = new EodPublished(today, closes, clock.instant());
        outbox.enqueue(Topology.EVENTS, Topology.RK_MARKET_EOD, EodPublished.TYPE, "EOD-" + today, event);
        log.info("EOD close {} published for {} securities", today, closes.size());
        return event;
    }

    QuoteResponse toQuote(AssetEntity a) {
        BigDecimal last = a.effectivePrice();
        BigDecimal change = null;
        BigDecimal changePct = null;
        if (last != null && a.getPreviousClose() != null && a.getType() == AssetType.SECURITY) {
            change = last.subtract(a.getPreviousClose()).setScale(4, RoundingMode.HALF_UP);
            if (a.getPreviousClose().signum() != 0) {
                changePct = change.multiply(BigDecimal.valueOf(100))
                        .divide(a.getPreviousClose(), 2, RoundingMode.HALF_UP);
            }
        }
        return new QuoteResponse(a.getCode(), last, a.getLastTradeAt(), a.getPreviousClose(), change, changePct,
                a.getEodClose(), a.getEodDate(), sessions.sessionOf(a), a.getCurrency());
    }

    private AssetEntity asset(String code) {
        return assetRepository.findById(code).orElseThrow(() -> PortfolioException.assetNotFound(code));
    }
}
