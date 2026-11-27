package com.aftercare.aftercareapi.Models.Dto;

/** Count-only answer for the patient page badge: no items, no clinic data. */
public record PublicUnreadCountDTO(long unreadCount) {
}
