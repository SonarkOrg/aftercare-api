package com.aftercare.aftercareapi.Models.Dto;

/** Answer of the three link revocation endpoints (PRIV-A-06). {@code revoked} may be 0: revoking is idempotent. */
public record RevokedLinksDTO(int revoked) {
}
