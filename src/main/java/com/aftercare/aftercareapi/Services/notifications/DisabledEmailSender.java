package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.NotificationChannel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Sender of a channel whose provider is {@code off} (PRIV-A-49). It exists so that exactly one sender is registered per
 * channel; it never reports success. In practice it is not reached: enqueue refuses a channel whose provider is off and
 * the dispatcher cancels rows queued before the switch.
 */
@Component
@ConditionalOnProperty(name = "aftercare.notifications.email.provider", havingValue = "off")
public class DisabledEmailSender implements NotificationSender {

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public SendResult send(OutboundMessage m) {
        return new SendResult.Permanent("CHANNEL_OFF");
    }
}
