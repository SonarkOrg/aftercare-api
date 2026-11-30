-- PRIV-A-44: a link opens only its own messages; reception-issued links open none; staff display/copy of a code is audited
ALTER TABLE patient_messages ADD COLUMN follow_up_id BIGINT;
ALTER TABLE patient_messages ADD COLUMN appointment_id BIGINT;
CREATE INDEX idx_messages_fu ON patient_messages (patient_id, follow_up_id, id);
CREATE INDEX idx_messages_appt ON patient_messages (patient_id, appointment_id, id);
-- patient-sent messages inherit the context of the link they were sent through; legacy staff messages keep both null
UPDATE patient_messages SET
    follow_up_id = (SELECT l.follow_up_id FROM patient_access_links l WHERE l.id = patient_messages.access_link_id),
    appointment_id = (SELECT l.appointment_id FROM patient_access_links l WHERE l.id = patient_messages.access_link_id)
 WHERE access_link_id IS NOT NULL;

ALTER TABLE patient_access_links ADD COLUMN opens_thread BOOLEAN DEFAULT TRUE NOT NULL;
UPDATE patient_access_links SET opens_thread = FALSE
 WHERE created_by IN (SELECT auth0subject FROM staff_members WHERE access_role = 'RECEPTION' AND auth0subject IS NOT NULL);

-- audit: staff display and copy of a plaintext link code (all V9 values kept)
ALTER TABLE audit_events DROP CONSTRAINT IF EXISTS audit_events_action_check;
ALTER TABLE audit_events ADD CONSTRAINT audit_events_action_check CHECK (action IN (
    'PATIENT_FILE_VIEWED','PATIENT_UPDATED','PATIENT_DELETED',
    'HEALTH_NUMBER_SET','HEALTH_NUMBER_CLEARED','HEALTH_NUMBER_REVEALED',
    'MEDICAL_ITEM_ADDED','MEDICAL_ITEM_UPDATED','MEDICAL_ITEM_REMOVED',
    'CONTACT_ADDED','CONTACT_UPDATED','CONTACT_REMOVED',
    'CARE_TEAM_ASSIGNED','CARE_TEAM_UNASSIGNED',
    'NOTE_CREATED','NOTE_EDITED','NOTE_DELETED',
    'DOCUMENT_UPLOADED','DOCUMENT_DOWNLOADED','DOCUMENT_DELETED',
    'MESSAGE_SENT','MESSAGES_VIEWED','AUDIT_LOG_VIEWED',
    'STAFF_CREATED','STAFF_UPDATED','STAFF_DEACTIVATED','STAFF_REACTIVATED',
    'CLINIC_SETTINGS_UPDATED',
    'STAFF_ROLE_CHANGED','STAFF_BOOTSTRAPPED','ACCESS_DENIED',
    'CONTACT_PREFERENCES_UPDATED','NOTIFICATION_REQUESTED','NOTIFICATION_SETTINGS_UPDATED',
    'RETENTION_SETTINGS_UPDATED','RETENTION_DRY_RUN','RETENTION_PURGE',
    'APPOINTMENT_VIEWED','APPOINTMENT_LIST_VIEWED','APPOINTMENT_ARRIVED','APPOINTMENT_ARRIVAL_UNDONE',
    'ACCESS_LINK_ISSUED',
    'PATIENT_CREATED','PATIENT_SEARCHED','HEALTH_CARD_UPDATED','DUPLICATE_OVERRIDDEN','DUPLICATE_FLAGGED',
    'DUPLICATE_FLAG_CLEARED','SEARCH_LIMIT_REACHED','APPOINTMENT_CARD_NOTED',
    'PATIENT_LIST_VIEWED','PATIENT_DATA_VIEWED','AGGREGATE_VIEWED',
    'FOLLOW_UP_CREATED','FOLLOW_UP_CLOSED',
    'APPOINTMENT_CREATED','APPOINTMENT_UPDATED','APPOINTMENT_STATUS_CHANGED','APPOINTMENT_DELETED',
    'ALERT_ACKNOWLEDGED','ALERT_RESOLVED',
    'LINK_OPENED','LINK_SUBMITTED','LINK_THREAD_VIEWED','LINK_LOOKUP_FAILED',
    'ACCESS_LINK_REVOKED','PRIVACY_GATE_CHANGED',
    'ACCESS_LINK_CODE_SHOWN','ACCESS_LINK_CODE_COPIED'));
