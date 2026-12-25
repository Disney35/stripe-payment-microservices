
package com.hulkhiretech.payments.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.hulkhiretech.payments.dto.StripeWebhookUpdateRequest;
import com.hulkhiretech.payments.entity.PaymentTransaction;
import com.hulkhiretech.payments.service.PaymentProcessingService;

@RestController
@RequestMapping("/v1/payment-transactions")
public class PaymentProcessingController {

    private final PaymentProcessingService service;

    public PaymentProcessingController(
            PaymentProcessingService service) {

        this.service = service;
    }

    // Create a new payment transaction
    @PostMapping
    public ResponseEntity<PaymentTransaction> createTransaction(
            @RequestBody PaymentTransaction transaction) {

        PaymentTransaction saved =
                service.createTransaction(transaction);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(saved);
    }

    // Get transaction by merchant reference
    @GetMapping("/{merchantTxnReference}")
    public ResponseEntity<PaymentTransaction> getTransaction(
            @PathVariable String merchantTxnReference) {

        return service.getByMerchantTxnReference(
                merchantTxnReference)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Get transaction by Stripe session ID
    @GetMapping("/by-session/{stripeSessionId}")
    public ResponseEntity<PaymentTransaction> getByStripeSession(
            @PathVariable String stripeSessionId) {

        return service.getByStripeSessionId(stripeSessionId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Attach Stripe Checkout Session ID to an existing transaction
    @PutMapping("/{merchantTxnReference}/stripe-session")
    public ResponseEntity<?> attachStripeSessionId(
            @PathVariable String merchantTxnReference,
            @RequestParam String stripeSessionId) {

        try {

            PaymentTransaction updated =
                    service.attachStripeSessionId(
                            merchantTxnReference,
                            stripeSessionId);

            return ResponseEntity.ok(updated);

        } catch (IllegalArgumentException exception) {

            return ResponseEntity.badRequest()
                    .body(exception.getMessage());
        }
    }

    // Manual payment status update - development only
    @PutMapping("/{merchantTxnReference}/status")
    public ResponseEntity<PaymentTransaction> updatePaymentStatus(
            @PathVariable String merchantTxnReference,
            @RequestParam String paymentStatus) {

        try {

            PaymentTransaction updated =
                    service.updatePaymentStatus(
                            merchantTxnReference,
                            paymentStatus);

            return ResponseEntity.ok(updated);

        } catch (IllegalArgumentException exception) {

            return ResponseEntity.notFound().build();
        }
    }

    // Receive Stripe webhook update from Stripe Provider Service
    @PostMapping("/stripe-webhook")
    public ResponseEntity<String> processStripeWebhook(
            @RequestBody StripeWebhookUpdateRequest request) {

        try {

            String result =
                    service.processStripeWebhook(request);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException exception) {

            return ResponseEntity.badRequest()
                    .body(exception.getMessage());
        }
    }

    // Get all payment transactions
    @GetMapping
    public ResponseEntity<List<PaymentTransaction>> getAllTransactions() {

        return ResponseEntity.ok(service.getAllTransactions());
    }
}
