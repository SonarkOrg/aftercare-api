package com.aftercare.aftercareapi.Models;

import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.NotificationChannel;
import com.aftercare.aftercareapi.Enums.SharedCardReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "patients")
public class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private String gender;
    private Address address;
    private LocalDate dateOfBirth;
    /** AES-GCM ciphertext of the RAMQ number ("v1:..."). Never logged, never serialized. */
    @Column(length = 512)
    private String healthNumberEnc;
    /** "•••• •••• ••12" (from V8: the last two characters only). */
    @Column(length = 20)
    private String healthNumberMasked;
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private NotificationChannel preferredChannel = NotificationChannel.EMAIL;
    /** Null means the clinic default language. */
    @Enumerated(EnumType.STRING)
    @Column(length = 8)
    private Language preferredLanguage;
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ContactConsent contactConsent = ContactConsent.UNKNOWN;
    private Instant contactConsentUpdatedAt;
    @Column(length = 255)
    private String contactConsentUpdatedBySub;
    @Column(length = 255)
    private String contactConsentUpdatedByName;

    /** Keyed blind index of the normalized number ({@code PhiCrypto.blindIndex}); equality lookup only. Never returned, never logged. */
    @Column(length = 64)
    private String healthNumberHash;
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private SharedCardReason healthNumberSharedReason;
    private Instant healthNumberSetAt;
    @Column(length = 255)
    private String healthNumberSetBySub;
    /** DESK | CLINICAL. */
    @Column(length = 8)
    private String healthNumberSetSource;
    private Integer healthCardExpiryYear;
    private Integer healthCardExpiryMonth;
    /** STAFF | PATIENT. */
    @Column(length = 8)
    private String healthCardExpirySource;
    private Instant healthCardExpirySetAt;
    private Instant healthCardSeenAt;
    @Column(length = 255)
    private String healthCardSeenBySub;
    /** Search keys (NameKeys): upper-case, accent-free, no separators. */
    @Column(length = 255)
    private String firstNameKey;
    @Column(length = 255)
    private String lastNameKey;
    @Column(length = 512)
    private String nameTokens;
    /** Reversed digits of the phone (PhoneKeys.rev). */
    @Column(length = 20)
    private String phoneRev;
    private Instant emailChangedAt;
    private Instant phoneChangedAt;
    private Instant dobChangedAt;
}
