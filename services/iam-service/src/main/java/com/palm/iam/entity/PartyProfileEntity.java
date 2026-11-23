package com.palm.iam.entity;

import com.palm.iam.support.StringListConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Client profile ("profile details"): name, contacts, address, tax and suitability data, alert preferences. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "party_profile")
public class PartyProfileEntity {

    @Id
    private Long partyId;

    @Column(nullable = false, length = 128)
    private String givenName;

    @Column(nullable = false, length = 128)
    private String familyName = "";

    @Column(length = 255)
    private String email;

    @Column(length = 32)
    private String phone;

    @Column(length = 255)
    private String street;

    @Column(length = 128)
    private String city;

    @Column(length = 64)
    private String state;

    @Column(length = 16)
    private String postalCode;

    @Column(length = 3)
    private String country;

    @Column(length = 8)
    private String taxIdType;

    @Column(length = 4)
    private String taxIdLast4;

    @Column(length = 3)
    private String citizenship;

    @Column(length = 3)
    private String taxResidency;

    @Column(length = 32)
    private String employmentStatus;

    @Column(length = 16)
    private String riskTolerance;

    @Column(length = 32)
    private String investmentObjective;

    @Convert(converter = StringListConverter.class)
    @Column(name = "notification_channels", nullable = false, length = 255)
    private List<String> notificationChannels = new ArrayList<>();

    @Convert(converter = StringListConverter.class)
    @Column(name = "muted_alert_types", nullable = false, length = 1000)
    private List<String> mutedAlertTypes = new ArrayList<>();

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    /** "givenName familyName", or just givenName for entities (familyName empty). */
    public String fullName() {
        return familyName == null || familyName.isBlank() ? givenName : givenName + " " + familyName;
    }
}
