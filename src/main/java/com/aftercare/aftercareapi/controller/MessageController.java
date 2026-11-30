package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Models.Dto.*;
import com.aftercare.aftercareapi.Services.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Staff messaging: the shared clinic inbox and per-patient threads. */
@RestController
public class MessageController {

    private final MessageService messages;
    private final ActorResolver actors;
    private final AuditService audit;
    private final StaffLimits limits;

    public MessageController(MessageService messages, ActorResolver actors, AuditService audit, StaffLimits limits) {
        this.limits = limits;
        this.messages = messages;
        this.actors = actors;
        this.audit = audit;
    }

    @GetMapping("/api/messages/inbox")
    public ResponseEntity<?> inbox(@AuthenticationPrincipal Jwt jwt) {
        var refused = limits.charge(actors.from(jwt), StaffLimiter.KIND_LIST, StaffLimits.LIST_MESSAGE);
        if (refused.isPresent()) return refused.get();
        List<ConversationDTO> out = messages.inbox();
        audit.recordListView(actors.from(jwt), AuditAction.PATIENT_LIST_VIEWED, AuditResource.MESSAGE,
                out.stream().map(ConversationDTO::patientId).toList(), "list=inbox");
        return ResponseEntity.ok(out);
    }

    @GetMapping("/api/messages/unread-count")
    public UnreadCountDTO unreadCount(@AuthenticationPrincipal Jwt jwt) {
        UnreadCountDTO out = messages.unreadCount();
        // no patient identity: one aggregate row per actor per day (a 30 s poll must not bury real reads)
        audit.recordDaily(actors.from(jwt), AuditAction.AGGREGATE_VIEWED, AuditResource.MESSAGE, null, "aggregate=unread-count");
        return out;
    }

    @GetMapping("/api/patients/{id:\\d+}/messages")
    public ThreadDTO thread(@PathVariable Long id, @RequestParam(required = false) Long before,
                            @RequestParam(defaultValue = "50") int limit, @AuthenticationPrincipal Jwt jwt) {
        ThreadDTO result = messages.thread(id, before, limit);
        // PRIV-A-02: every page. The first page is a row per call; any older page (any cursor) once per actor/patient/day.
        if (before == null) {
            audit.recordAccess(actors.from(jwt), AuditAction.MESSAGES_VIEWED, id, AuditResource.MESSAGE, null, "page=first");
        } else {
            audit.recordDaily(actors.from(jwt), AuditAction.MESSAGES_VIEWED, AuditResource.MESSAGE, id, "page=older");
        }
        return result;
    }

    @PostMapping("/api/patients/{id:\\d+}/messages")
    public ResponseEntity<MessageDTO> send(@PathVariable Long id, @Valid @RequestBody MessageSendRequest body,
                                           @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED).body(messages.send(id, body, actors.from(jwt)));
    }

    @PostMapping("/api/patients/{id:\\d+}/messages/read")
    public ResponseEntity<Void> markRead(@PathVariable Long id, @Valid @RequestBody MarkReadRequest body,
                                         @AuthenticationPrincipal Jwt jwt) {
        messages.markRead(id, body, actors.from(jwt));
        return ResponseEntity.noContent().build();
    }
}
