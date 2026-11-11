package com.palm.domain.port;

/**
 * Documents on file that authorize money movement.
 * <ul>
 *   <li>LOA - one-time Letter of Authorization for a third-party transfer (single use);</li>
 *   <li>SLOA - Standing LOA: repeated transfers to one fixed payee (SEC 2017 no-action letter);</li>
 *   <li>IRA_DISTRIBUTION_FORM - distribution request with withholding election for IRA -> non-IRA.</li>
 * </ul>
 */
public enum AuthorizationType {
    LOA,
    SLOA,
    IRA_DISTRIBUTION_FORM
}
