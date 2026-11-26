package com.palm.portfolio.service;

/**
 * Which price values a position: {@code EOD} — official close of the last trading day (statements, NAV);
 * {@code LAST} — last trade (intraday). EOD falls back to the last price when there is no close yet.
 */
public enum PriceBasis {
    EOD, LAST
}
