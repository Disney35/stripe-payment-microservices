
package com.hulkhiretech.payments.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hulkhiretech.payments.dto.StripeWebhookUpdateRequest;
import com.hulkhiretech.payments.entity.PaymentTransaction;
import com.hulkhiretech.payments.repository.PaymentTransactionRepository;
import com.hulkhiretech.payments.repository.StripeWebhookEventRepository;

@Service
public class PaymentProcessingService {

    private final PaymentTransactionRepository repository;

    private final StripeWebhookEventRepository webhookEventRepository;

    public PaymentProcessingService(
            PaymentTransactionRepository repository,
            StripeWebhookEventRepository webhookEventRepository) {

        this.repository = repository;
        this.webhookEventRepository = webhookEventRepository;
    }

    // Create a new payment transaction.
    @Transactional
    public PaymentTransaction createTransaction(
            PaymentTransaction transaction) {

        Optional<PaymentTransaction> existing =
                repository.findByMerchantTxnReference(
                        transaction.getMerchantTxnReference());

        if (existing.isPresent()) {
            throw new IllegalArgumentException(
                    "Merchant transaction reference already exists");
        }

        transaction.setPaymentStatus("PENDING");

        return repository.save(transaction);
    }

    // Get transaction by merchant reference.
    @Transactional(readOnly = true)
    public Optional<PaymentTransaction> getByMerchantTxnReference(
            String merchantTxnReference) {

        return repository.findByMerchantTxnReference(
                merchantTxnReference);
    }

    // Get transaction by Stripe session ID.
    @Transactional(readOnly = true)
    public Optional<PaymentTransaction> getByStripeSessionId(
            String stripeSessionId) {

        return repository.findByStripeSessionId(stripeSessionId);
    }

    // Attach Stripe Checkout Session ID.
    @Transactional
    public PaymentTransaction attachStripeSessionId(
            String merchantTxnReference,
            String stripeSessionId) {

        if (merchantTxnReference == null
                || merchantTxnReference.isBlank()
                || stripeSessionId == null
                || stripeSessionId.isBlank()) {

            throw new IllegalArgumentException(
                    "Merchant transaction reference and Stripe session ID are required");
        }

        PaymentTransaction transaction =
                repository.findByMerchantTxnReference(
                        merchantTxnReference)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Transaction not found"));

        String existingSessionId =
                transaction.getStripeSessionId();

        if (existingSessionId != null
                && !existingSessionId.isBlank()) {

            if (existingSessionId.equals(stripeSessionId)) {
                return transaction;
            }

            throw new IllegalArgumentException(
                    "A different Stripe session is already attached to this transaction");
        }

        transaction.setStripeSessionId(stripeSessionId);

        return repository.save(transaction);
    }

    // Existing manual status update method.
    @Transactional
    public PaymentTransaction updatePaymentStatus(
            String merchantTxnReference,
            String paymentStatus) {

        PaymentTransaction transaction =
                repository.findByMerchantTxnReference(
                        merchantTxnReference)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Transaction not found"));

        transaction.setPaymentStatus(paymentStatus);

        return repository.save(transaction);
    }

    // Get all transactions.
    @Transactional(readOnly = true)
    public List<PaymentTransaction> getAllTransactions() {

        return repository.findAll();
    }

    // Process Stripe webhook with atomic event handling.
    @Transactional
    public String processStripeWebhook(
            StripeWebhookUpdateRequest request) {

        if (request == null
                || request.getStripeEventId() == null
                || request.getStripeEventId().isBlank()
                || request.getStripeSessionId() == null
                || request.getStripeSessionId().isBlank()
                || request.getMerchantTxnReference() == null
                || request.getMerchantTxnReference().isBlank()
                || request.getEventType() == null
                || request.getEventType().isBlank()
                || request.getPaymentStatus() == null
                || request.getPaymentStatus().isBlank()) {

            throw new IllegalArgumentException(
                    "Webhook details are incomplete");
        }

        String expectedStatus;

        // Validate Stripe event type.
        switch (request.getEventType()) {

            case "checkout.session.completed":
            case "checkout.session.async_payment_succeeded":
                expectedStatus = "SUCCESS";
                break;

            case "checkout.session.async_payment_failed":
            case "checkout.session.expired":
                expectedStatus = "FAILED";
                break;

            default:
                throw new IllegalArgumentException(
                        "Unsupported Stripe event");
        }

        if (!expectedStatus.equals(request.getPaymentStatus())) {
            throw new IllegalArgumentException(
                    "Invalid payment status for Stripe event");
        }

        // Find transaction using Stripe session ID.
        PaymentTransaction transaction =
                repository.findByStripeSessionId(
                        request.getStripeSessionId())
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Stripe session not found"));

        // Verify merchant transaction reference.
        if (!request.getMerchantTxnReference()
                .equals(transaction.getMerchantTxnReference())) {

            throw new IllegalArgumentException(
                    "Merchant transaction reference mismatch");
        }

        // Claim event as PROCESSING.
        int inserted = webhookEventRepository.claimEvent(
                request.getStripeEventId(),
                request.getStripeSessionId(),
                request.getMerchantTxnReference(),
                request.getEventType());

        if (inserted == 0) {

            return "DUPLICATE";
        }

        String currentStatus = transaction.getPaymentStatus();

        // Protect an already-finalized transaction.
        if ("SUCCESS".equals(currentStatus)
                || "FAILED".equals(currentStatus)) {

            if (!currentStatus.equals(expectedStatus)) {

                throw new IllegalArgumentException(
                        "Transaction already has a different final status");
            }

            // Same final status: mark this event processed.
            webhookEventRepository.markEventProcessed(
                    request.getStripeEventId());

            return "ALREADY_PROCESSED";
        }

        if (!"PENDING".equals(currentStatus)) {

            throw new IllegalArgumentException(
                    "Invalid current payment status");
        }

        // Update payment transaction.
        transaction.setPaymentStatus(expectedStatus);

        repository.save(transaction);

        // Mark event PROCESSED only after payment update.
        int updated = webhookEventRepository.markEventProcessed(
                request.getStripeEventId());

        if (updated != 1) {

            throw new IllegalStateException(
                    "Unable to mark Stripe webhook event as PROCESSED");
        }

        return "UPDATED";
    }
}
