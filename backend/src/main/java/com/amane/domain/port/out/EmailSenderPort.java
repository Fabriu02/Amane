package com.amane.domain.port.out;

/**
 * Outbound port for decoupled asynchronous email delivery (RN-019, architect.md §6.4).
 */
public interface EmailSenderPort {

    void sendEmail(String recipientEmail, String subject, String body);
}
