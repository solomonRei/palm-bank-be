package com.palm.service.source.external;

/** Holding in the format of the (simulated) external system: the amount is a string. */
public record ExternalHoldingDto(String instrument, String amount) {
}
