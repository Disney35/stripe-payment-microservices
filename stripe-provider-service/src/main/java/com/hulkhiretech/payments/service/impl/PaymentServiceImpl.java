
package com.hulkhiretech.payments.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import com.hulkhiretech.payments.http.HttpRequest;
import com.hulkhiretech.payments.http.HttpServiceEngine;
import com.hulkhiretech.payments.pojo.CreatePaymentReq;
import com.hulkhiretech.payments.pojo.PaymentResponse;
import com.hulkhiretech.payments.service.ValidationService;
import com.hulkhiretech.payments.service.helper.CreatePaymentHelper;
import com.hulkhiretech.payments.service.interfaces.PaymentService;
import com.hulkhiretech.payments.stripe.CheckoutSessionResponse;
import com.hulkhiretech.payments.utl.JsonUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final HttpServiceEngine httpServiceEngine;

    private final CreatePaymentHelper createPaymentHelper;

    private final JsonUtil jsonUtil;

    private final ValidationService validationService;

    // Payment Processing Service base URL
    @Value("${payment.processing.base-url:http://localhost:8084}")
    private String paymentProcessingBaseUrl;

    /**
     * Creates a Stripe payment session and attaches its session ID
     * to the existing payment transaction.
     */
    @Override
    public PaymentResponse createPayment(CreatePaymentReq createPaymentReq) {

        log.info("Processing payment creation logic... createPaymentReq: {}",
                createPaymentReq);

        // Step 1: Validate incoming request
        validationService.isValid(createPaymentReq);

        // Step 2: Prepare Stripe Checkout Session request
        HttpRequest httpRequest = createPaymentHelper
                .prepareStripeCreateSessionRequest(createPaymentReq);

        // Step 3: Call Stripe API
        ResponseEntity<String> httpResponse =
                httpServiceEngine.makeHttpCall(httpRequest);

        log.info("Received response from Stripe: {}", httpResponse);

        // Step 4: Process Stripe response
        CheckoutSessionResponse checkoutSession =
                createPaymentHelper.processStripeResponse(httpResponse);

        log.info("Stripe Checkout Session created: {}", checkoutSession);

        if (checkoutSession == null
                || checkoutSession.getId() == null
                || checkoutSession.getId().isBlank()) {

            throw new IllegalStateException(
                    "Stripe Checkout Session ID is missing");
        }

        // Step 5: Attach Stripe Session ID to Processing transaction
        attachStripeSessionId(
                createPaymentReq.getMerchantTxnRef(),
                checkoutSession.getId());

        // Step 6: Map Stripe response to internal response
        PaymentResponse paymentResponse =
                mapCheckoutSessionToPaymentResponse(checkoutSession);

        log.info("Payment response created successfully: {}", paymentResponse);

        return paymentResponse;
    }

    /**
     * Saves the Stripe Checkout Session ID in Payment Processing Service.
     */
    private void attachStripeSessionId(
            String merchantTxnReference,
            String stripeSessionId) {

        log.info(
                "Attaching Stripe Session ID. Merchant Reference: {}, Session ID: {}",
                merchantTxnReference,
                stripeSessionId);

        if (merchantTxnReference == null
                || merchantTxnReference.isBlank()) {

            throw new IllegalArgumentException(
                    "Merchant transaction reference is missing");
        }

        String url = UriComponentsBuilder
                .fromUriString(paymentProcessingBaseUrl)
                .pathSegment(
                        "v1",
                        "payment-transactions",
                        merchantTxnReference,
                        "stripe-session")
                .queryParam("stripeSessionId", stripeSessionId)
                .build()
                .encode()
                .toUriString();

        HttpRequest request = new HttpRequest();

        request.setHttpMethod(HttpMethod.PUT);
        request.setUrl(url);
        request.setHttpHeaders(new HttpHeaders());
        request.setRequestData(null);

        ResponseEntity<String> response =
                httpServiceEngine.makeHttpCall(request);

        log.info(
                "Payment Processing Session attachment response. Status: {}, Body: {}",
                response.getStatusCode(),
                response.getBody());

        if (!response.getStatusCode().is2xxSuccessful()) {

            log.error(
                    "Failed to attach Stripe Session ID. Status: {}, Body: {}",
                    response.getStatusCode(),
                    response.getBody());

            throw new IllegalStateException(
                    "Unable to attach Stripe Session ID to payment transaction");
        }

        log.info(
                "Stripe Session ID successfully attached to transaction: {}",
                merchantTxnReference);
    }

    /**
     * Maps CheckoutSessionResponse to PaymentResponse.
     */
    public PaymentResponse mapCheckoutSessionToPaymentResponse(
            CheckoutSessionResponse checkoutSession) {

        if (checkoutSession == null) {

            log.warn(
                    "mapCheckoutSessionToPaymentResponse called with null checkoutSession");

            return null;
        }

        PaymentResponse paymentResponse = new PaymentResponse();

        paymentResponse.setStripeSessionId(checkoutSession.getId());
        paymentResponse.setHostedPageUrl(checkoutSession.getUrl());

        log.info("Mapped CheckoutSessionResponse to PaymentResponse: {}",
                paymentResponse);

        return paymentResponse;
    }
}
