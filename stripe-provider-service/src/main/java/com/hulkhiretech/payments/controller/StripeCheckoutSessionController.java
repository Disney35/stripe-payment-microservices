
package com.hulkhiretech.payments.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hulkhiretech.payments.service.StripeCheckoutSessionService;
import com.hulkhiretech.payments.stripe.CheckoutSessionResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/v1/stripe/checkout-sessions")
@RequiredArgsConstructor
@Slf4j
public class StripeCheckoutSessionController {

    private final StripeCheckoutSessionService stripeCheckoutSessionService;

    @PostMapping("/{sessionId}/expire")
    public ResponseEntity<CheckoutSessionResponse> expireSession(
            @PathVariable("sessionId") String sessionId) {

        System.out.println(
                ">>> STRIPE EXPIRE CONTROLLER CALLED <<<"
        );

        log.info("========================================");
        log.info("Stripe Checkout Session Expiration API called");
        log.info("Session ID received: {}", sessionId);
        log.info("========================================");

        CheckoutSessionResponse response =
                stripeCheckoutSessionService.expireSession(sessionId);

        log.info(
                "Stripe expiration operation completed. Session ID: {}, Status: {}",
                response.getId(),
                response.getStatus()
        );

        return ResponseEntity.ok(response);
    }
}
