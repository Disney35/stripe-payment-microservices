
package com.hulkhiretech.payments.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hulkhiretech.payments.http.HttpRequest;
import com.hulkhiretech.payments.http.HttpServiceEngine;
import com.hulkhiretech.payments.stripe.CheckoutSessionResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class StripeCheckoutSessionService {

    private final HttpServiceEngine httpServiceEngine;
    private final ObjectMapper objectMapper;

    @Value("${stripe.api.key}")
    private String stripeApiKey;

    @Value("${stripe.create.session.url}")
    private String stripeCreateSessionUrl;

    public CheckoutSessionResponse expireSession(String sessionId) {

        if (sessionId == null
                || !sessionId.matches("cs_(test|live)_[A-Za-z0-9]+")) {
            throw new IllegalArgumentException(
                    "Invalid Stripe Checkout Session ID");
        }

        if (stripeApiKey == null || stripeApiKey.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Stripe API key is missing from configuration");
        }

        log.info("Checking Stripe Checkout Session before expiration");

        String baseUrl = stripeCreateSessionUrl.trim().replaceAll("/+$", "");

        String sessionUrl = UriComponentsBuilder
                .fromUriString(baseUrl)
                .pathSegment(sessionId)
                .build()
                .toUriString();

        CheckoutSessionResponse existingSession =
                callStripe(HttpMethod.GET, sessionUrl);

        String status = existingSession.getStatus();
        String paymentStatus = existingSession.getPaymentStatus();

        log.info("Stripe session status: {}, payment status: {}",
                status, paymentStatus);

        if ("complete".equalsIgnoreCase(status)
                || "paid".equalsIgnoreCase(paymentStatus)) {

            log.info("Session already completed/paid. Expiration skipped.");
            return existingSession;
        }

        if ("expired".equalsIgnoreCase(status)) {
            log.info("Stripe session is already expired.");
            return existingSession;
        }

        if (!"open".equalsIgnoreCase(status)
                || !"unpaid".equalsIgnoreCase(paymentStatus)) {

            throw new IllegalStateException(
                    "Session is not eligible for expiration. Status: "
                            + status + ", payment status: " + paymentStatus);
        }

        String expireUrl = UriComponentsBuilder
                .fromUriString(baseUrl)
                .pathSegment(sessionId, "expire")
                .build()
                .toUriString();

        log.info("Requesting Stripe Checkout Session expiration");

        CheckoutSessionResponse expiredSession =
                callStripe(HttpMethod.POST, expireUrl);

        if (!"expired".equalsIgnoreCase(expiredSession.getStatus())) {
            throw new IllegalStateException(
                    "Stripe did not confirm session expiration");
        }

        log.info("Stripe Checkout Session successfully expired.");

        return expiredSession;
    }

    private CheckoutSessionResponse callStripe(
            HttpMethod method,
            String url) {

        try {

            HttpHeaders headers = new HttpHeaders();

            // Stripe authentication: Secret API key as username,
            // empty password.
            headers.setBasicAuth(stripeApiKey.trim(), "");

            headers.setAccept(
                    List.of(MediaType.APPLICATION_JSON));

            HttpRequest request = new HttpRequest();

            request.setHttpMethod(method);
            request.setUrl(url);
            request.setHttpHeaders(headers);
            request.setRequestData(null);

            log.info("Calling Stripe API. Method: {}, URL: {}",
                    method, url);

            ResponseEntity<String> response =
                    httpServiceEngine.makeHttpCall(request);

            if (response == null) {
                throw new IllegalStateException(
                        "Stripe returned no response");
            }

            if (!response.getStatusCode().is2xxSuccessful()) {

                // Stripe error details help identify authentication issues.
                String errorBody = response.getBody();

                log.error(
                        "Stripe API rejected request. HTTP Status: {}, Response: {}",
                        response.getStatusCode(),
                        errorBody);

                throw new IllegalStateException(
                        "Stripe API request failed. HTTP status: "
                                + response.getStatusCode()
                                + ", Response: "
                                + errorBody);
            }

            if (response.getBody() == null) {
                throw new IllegalStateException(
                        "Stripe returned an empty response");
            }

            return objectMapper.readValue(
                    response.getBody(),
                    CheckoutSessionResponse.class);

        } catch (Exception e) {

            log.error("Stripe Checkout Session API operation failed: {}",
                    e.getMessage());

            throw new IllegalStateException(
                    "Unable to process Stripe Checkout Session: "
                            + e.getMessage(),
                    e);
        }
    }
}
