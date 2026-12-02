package com.palm.alert.directory;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Who receives alerts and how: owners of an account and their notification preferences (from IAM). */
public interface NotificationDirectory {

    record Recipient(Long partyId, String email, String phone, Set<String> channels, Set<String> mutedAlertTypes) {
    }

    /** Owners of the account that have a profile. Throws {@link DirectoryUnavailableException}. */
    List<Recipient> accountRecipients(Long accountId);

    Optional<Recipient> party(Long partyId);

    class DirectoryUnavailableException extends RuntimeException {
        public DirectoryUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
