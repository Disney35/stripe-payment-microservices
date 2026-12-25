
package com.hulkhiretech.payments.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "stripe_webhook_event")
public class StripeWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stripeEventId", nullable = false, unique = true)
    private String stripeEventId;

    @Column(name = "stripeSessionId", nullable = false)
    private String stripeSessionId;

    @Column(name = "merchantTxnReference", nullable = false)
    private String merchantTxnReference;

    @Column(name = "eventType", nullable = false)
    private String eventType;

    @Column(name = "processingStatus", nullable = false)
    private String processingStatus = "PROCESSED";

    @Column(name = "createdAt", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public StripeWebhookEvent() {
    }

    public Long getId() {
        return id;
    }

    public String getStripeEventId() {
        return stripeEventId;
    }

    public void setStripeEventId(String stripeEventId) {
        this.stripeEventId = stripeEventId;
    }

    public String getStripeSessionId() {
        return stripeSessionId;
    }

    public void setStripeSessionId(String stripeSessionId) {
        this.stripeSessionId = stripeSessionId;
    }

    public String getMerchantTxnReference() {
        return merchantTxnReference;
    }

    public void setMerchantTxnReference(String merchantTxnReference) {
        this.merchantTxnReference = merchantTxnReference;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getProcessingStatus() {
        return processingStatus;
    }

    public void setProcessingStatus(String processingStatus) {
        this.processingStatus = processingStatus;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
