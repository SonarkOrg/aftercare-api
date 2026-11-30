package com.aftercare.aftercareapi.Models.Dto;

import com.aftercare.aftercareapi.Enums.*;


public record MessageSendRequest(String body, Long followUpId, Long appointmentId) {

    /** Patient-side sends carry no context (the link decides). */
    public MessageSendRequest(String body) {
        this(body, null, null);
    }
}
