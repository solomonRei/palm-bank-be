package com.palm.iam.model;

/**
 * HO (Home Office) supervises advisors and has every right: four-eyes approval, policies, account
 * switches, ADA review of documents, document overrides. FA (Financial Advisor) reports to an HO and
 * works with the accounts they advise. CLIENT sees and moves money only on accounts their party owns.
 */
public enum Role { HO, FA, CLIENT }
