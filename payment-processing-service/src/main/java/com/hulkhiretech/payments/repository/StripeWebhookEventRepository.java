
package com.hulkhiretech.payments.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.hulkhiretech.payments.entity.StripeWebhookEvent;

public interface StripeWebhookEventRepository
        extends JpaRepository<StripeWebhookEvent, Long> {

    Optional<StripeWebhookEvent> findByStripeEventId(String stripeEventId);

    boolean existsByStripeEventId(String stripeEventId);

    @Modifying
    @Query(value = """
        INSERT IGNORE INTO stripe_webhook_event
        (stripeEventId, stripeSessionId, merchantTxnReference,
         eventType, processingStatus)
        VALUES (:eventId, :sessionId, :merchantRef,
                :eventType, 'PROCESSING')
        """, nativeQuery = true)
    int claimEvent(
            @Param("eventId") String eventId,
            @Param("sessionId") String sessionId,
            @Param("merchantRef") String merchantRef,
            @Param("eventType") String eventType);

    @Modifying
    @Query(value = """
        UPDATE stripe_webhook_event
        SET processingStatus = 'PROCESSED'
        WHERE stripeEventId = :eventId
        """, nativeQuery = true)
    int markEventProcessed(@Param("eventId") String eventId);
}
