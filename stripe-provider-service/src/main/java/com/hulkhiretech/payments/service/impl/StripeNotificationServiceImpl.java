package com.hulkhiretech.payments.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.hulkhiretech.payments.constant.ErrorCodeEnum;
import com.hulkhiretech.payments.exception.StripeProviderException;
import com.hulkhiretech.payments.service.StripeNotificationService;
import com.hulkhiretech.payments.stripe.CheckoutSessionResponse;
import com.hulkhiretech.payments.utl.JsonUtil;
import com.stripe.model.Event;
import com.stripe.net.Webhook;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class StripeNotificationServiceImpl
        implements StripeNotificationService {

    @Value("${stripe.webhook.endpoint-secret}")
    private String endpointSecret;

    @Value("${payment.processing.webhookUrl}")
    private String processingWebhookUrl;

    private static final List<String> SUCCESS_EVENTS = List.of(
            "checkout.session.completed",
            "checkout.session.async_payment_succeeded"
    );

    private static final List<String> FAILED_EVENTS = List.of(
            "checkout.session.async_payment_failed",
            "checkout.session.expired"
    );

    private static final String MERCHANT_TXN_REF = "merchantTxnRef";
    private static final String END_USER_ID = "endUserID";

    private final JsonUtil jsonUtil;

    private final RestClient restClient = RestClient.create();

    @Override
    public void processNotification(
            String stripeSignature,
            String jsonRequest) {

        log.info("Stripe webhook received");

        if (stripeSignature == null || stripeSignature.isBlank()
                || jsonRequest == null || jsonRequest.isBlank()) {

            throw new StripeProviderException(
                    ErrorCodeEnum.MISSING_STRIPE_SIGNATURE_OR_EMPTY_REQUEST
                            .getErrorCode(),
                    ErrorCodeEnum.MISSING_STRIPE_SIGNATURE_OR_EMPTY_REQUEST
                            .getErrorMessage(),
                    HttpStatus.BAD_REQUEST
            );
        }

        // STEP 1: Diagnose webhook secret without exposing it.
        logWebhookSecretDiagnostic();

        // STEP 2: Verify Stripe signature.
        Event event = isSignatureValid(stripeSignature, jsonRequest);

        log.info("Verified Stripe event. ID: {}, Type: {}",
                event.getId(), event.getType());

        // STEP 3: Ignore unsupported events.
        if (!SUCCESS_EVENTS.contains(event.getType())
                && !FAILED_EVENTS.contains(event.getType())) {

            log.info("Ignoring unsupported Stripe event: {}",
                    event.getType());

            return;
        }

        // STEP 4: Extract Checkout Session JSON.
        String notificationJson =
                event.getDataObjectDeserializer().getRawJson();

        if (notificationJson == null || notificationJson.isBlank()) {

            throw new StripeProviderException(
                    ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorCode(),
                    ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorMessage(),
                    HttpStatus.BAD_REQUEST
            );
        }

        CheckoutSessionResponse response =
                jsonUtil.convertJsonToObject(
                        notificationJson,
                        CheckoutSessionResponse.class);

        if (response == null || response.getId() == null
                || response.getId().isBlank()) {

            throw new StripeProviderException(
                    ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorCode(),
                    ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorMessage(),
                    HttpStatus.BAD_REQUEST
            );
        }

        // STEP 5: Extract and validate metadata.
        Map<String, String> metadata = response.getMetadata();

        if (metadata == null
                || metadata.get(MERCHANT_TXN_REF) == null
                || metadata.get(END_USER_ID) == null
                || metadata.get(MERCHANT_TXN_REF).isBlank()
                || metadata.get(END_USER_ID).isBlank()) {

            throw new StripeProviderException(
                    ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorCode(),
                    "Missing transaction metadata",
                    HttpStatus.BAD_REQUEST
            );
        }

        String merchantTxnRef = metadata.get(MERCHANT_TXN_REF);
        String endUserID = metadata.get(END_USER_ID);

        // STEP 6: Determine payment status.
        String paymentStatus;

        if (SUCCESS_EVENTS.contains(event.getType())) {

            if (!"paid".equalsIgnoreCase(response.getPaymentStatus())) {

                log.info(
                        "Payment is not completed yet. Session: {}, Payment status: {}",
                        response.getId(),
                        response.getPaymentStatus()
                );

                return;
            }

            paymentStatus = "SUCCESS";

        } else {

            // Final Checkout Session failure.
            paymentStatus = "FAILED";
        }

        // STEP 7: Notify Payment Processing Service.
        notifyProcessingService(
                event.getId(),
                event.getType(),
                response.getId(),
                merchantTxnRef,
                endUserID,
                paymentStatus
        );

        log.info(
                "Payment Processing Service notified. Event: {}, Reference: {}, Status: {}",
                event.getId(),
                merchantTxnRef,
                paymentStatus
        );
    }

    // Diagnostic: Never print the actual webhook secret.
    private void logWebhookSecretDiagnostic() {

        try {

            if (endpointSecret == null || endpointSecret.isBlank()) {

                log.error(
                        "WEBHOOK SECRET DIAGNOSTIC: Secret is missing or blank"
                );

                return;
            }

            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(endpointSecret.getBytes(StandardCharsets.UTF_8));

            StringBuilder fingerprint = new StringBuilder();

            for (int i = 0; i < 6; i++) {
                fingerprint.append(
                        String.format("%02x", hash[i] & 0xff)
                );
            }

            log.info(
                    "WEBHOOK SECRET DIAGNOSTIC: configured={}, length={}, fingerprint={}",
                    true,
                    endpointSecret.length(),
                    fingerprint
            );

        } catch (Exception exception) {

            log.error(
                    "Unable to calculate webhook secret diagnostic",
                    exception
            );
        }
    }

    // Notify Payment Processing Service.
    private void notifyProcessingService(
            String eventId,
            String eventType,
            String sessionId,
            String merchantTxnRef,
            String endUserID,
            String paymentStatus) {

        Map<String, String> request = Map.of(
                "stripeEventId", eventId,
                "stripeSessionId", sessionId,
                "merchantTxnReference", merchantTxnRef,
                "eventType", eventType,
                "paymentStatus", paymentStatus
        );

        try {

            String result = restClient.post()
                    .uri(processingWebhookUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(String.class);

            log.info(
                    "Processing Service response for event {}: {}",
                    eventId,
                    result
            );

        } catch (Exception exception) {

            log.error(
                    "Failed to notify Payment Processing Service. Event ID: {}",
                    eventId,
                    exception
            );

            // Propagate failure so Stripe can retry.
            throw exception;
        }
    }

    // Verify Stripe webhook signature.
    private Event isSignatureValid(
            String stripeSignature,
            String jsonRequest) {

        try {

            Event event = Webhook.constructEvent(
                    jsonRequest,
                    stripeSignature,
                    endpointSecret
            );

            log.info(
                    "Stripe signature verification successful: {}",
                    event.getId()
            );

            return event;

        } catch (Exception exception) {

            log.error(
                    "Stripe signature verification failed. Exception type: {}, Message: {}",
                    exception.getClass().getName(),
                    exception.getMessage(),
                    exception
            );

            throw new StripeProviderException(
                    ErrorCodeEnum.STRIPE_SIGNATURE_VERIFICATION_ERROR
                            .getErrorCode(),
                    ErrorCodeEnum.STRIPE_SIGNATURE_VERIFICATION_ERROR
                            .getErrorMessage(),
                    HttpStatus.BAD_REQUEST
            );
        }
    }
}
