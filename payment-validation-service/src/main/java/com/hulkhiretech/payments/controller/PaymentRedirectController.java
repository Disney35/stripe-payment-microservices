
package com.hulkhiretech.payments.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hulkhiretech.payments.http.HttpRequest;
import com.hulkhiretech.payments.http.HttpServiceEngine;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@Slf4j
@RequiredArgsConstructor
public class PaymentRedirectController {

    private final HttpServiceEngine httpServiceEngine;
    private final ObjectMapper objectMapper;

    @Value("${payment.processing.getTransactionUrl}")
    private String processingGetTransactionUrl;

    @Value("${stripe.provider.expire-session-url}")
    private String stripeExpireSessionUrl;

    @GetMapping(value = "/success", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> paymentSuccess(
            @RequestParam(name = "session_id", required = false)
            String sessionId) {

        log.info("Customer redirected to Stripe success URL");

        String safeSessionId = sessionId == null
                ? ""
                : sessionId.replaceAll("[^a-zA-Z0-9_]", "");

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>Payment Verification</title>
                    <meta name="viewport" content="width=device-width, initial-scale=1">

                    <style>
                        body {
                            font-family: Arial, sans-serif;
                            text-align: center;
                            padding: 60px 20px;
                            background: #f5f7fa;
                        }

                        .card {
                            background: white;
                            padding: 40px 25px;
                            border-radius: 14px;
                            max-width: 460px;
                            margin: auto;
                            box-shadow: 0 3px 15px #ddd;
                        }

                        h2 {
                            color: #2563eb;
                        }

                        .status {
                            font-size: 20px;
                            font-weight: bold;
                            margin: 25px 0;
                        }

                        .success { color: #159447; }
                        .pending { color: #d97706; }
                        .failed { color: #dc2626; }

                        .loader {
                            width: 32px;
                            height: 32px;
                            border: 4px solid #ddd;
                            border-top: 4px solid #2563eb;
                            border-radius: 50%;
                            animation: spin 1s linear infinite;
                            margin: 20px auto;
                        }

                        @keyframes spin {
                            to { transform: rotate(360deg); }
                        }

                        .hidden { display: none; }
                    </style>
                </head>

                <body>

                    <div class="card">

                        <h2>Payment Verification</h2>

                        <div id="loader" class="loader"></div>

                        <div id="status" class="status pending">
                            Checking payment status...
                        </div>

                        <p id="message">
                            Please wait while we verify your payment.
                        </p>

                        <p id="reference"></p>

                    </div>

                    <script>
                        const sessionId = "__SESSION_ID__";

                        const statusElement =
                            document.getElementById("status");

                        const messageElement =
                            document.getElementById("message");

                        const loader =
                            document.getElementById("loader");

                        const referenceElement =
                            document.getElementById("reference");

                        let attempts = 0;
                        const maxAttempts = 40;

                        function showResult(status, message) {

                            loader.classList.add("hidden");

                            statusElement.className = "status";

                            statusElement.textContent = status;

                            messageElement.textContent = message;

                            if (status === "SUCCESS") {
                                statusElement.classList.add("success");
                            } else if (status === "FAILED") {
                                statusElement.classList.add("failed");
                            } else {
                                statusElement.classList.add("pending");
                            }
                        }

                        async function verifyPayment() {

                            if (!sessionId) {

                                showResult(
                                    "PENDING",
                                    "Checkout Session ID is missing. Please contact support."
                                );

                                return;
                            }

                            if (attempts >= maxAttempts) {

                                showResult(
                                    "PENDING",
                                    "Verification is taking longer than expected. Please check your payment status later."
                                );

                                return;
                            }

                            attempts++;

                            try {

                                const response = await fetch(
                                    "/payment-verification/by-session/"
                                    + encodeURIComponent(sessionId)
                                );

                                if (!response.ok) {
                                    throw new Error("Verification unavailable");
                                }

                                const transaction = await response.json();

                                const status =
                                    String(transaction.paymentStatus || "")
                                    .toUpperCase();

                                referenceElement.textContent =
                                    "Transaction: "
                                    + (transaction.merchantTxnReference || "");

                                if (status === "SUCCESS") {

                                    showResult(
                                        "SUCCESS",
                                        "Your payment has been successfully verified."
                                    );

                                    return;
                                }

                                if (status === "FAILED") {

                                    showResult(
                                        "FAILED",
                                        "Your payment was unsuccessful. Please contact support."
                                    );

                                    return;
                                }

                                showResult(
                                    "PENDING",
                                    "Payment is being verified. Please do not make another payment."
                                );

                                setTimeout(verifyPayment, 3000);

                            } catch (error) {

                                showResult(
                                    "PENDING",
                                    "Unable to verify right now. Retrying automatically."
                                );

                                setTimeout(verifyPayment, 3000);
                            }
                        }

                        verifyPayment();
                    </script>

                </body>
                </html>
                """.replace("__SESSION_ID__", safeSessionId);

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(html);
    }

    @GetMapping(value = "/cancel", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> paymentCancelled(
            @RequestParam(name = "merchantTxnRef", required = false)
            String merchantTxnRef) {

        log.info("Customer redirected to Stripe cancel URL");

        String message =
                "Your Checkout session was cancelled or not completed.";

        try {
            if (merchantTxnRef == null || merchantTxnRef.isBlank()) {
                log.warn("Cancel redirect received without merchantTxnRef");
                message = "Transaction reference is missing. Please contact support.";
                return cancellationPage(message);
            }

            // 1. Retrieve the transaction from Payment Processing.
            String encodedReference = URLEncoder.encode(
                    merchantTxnRef, StandardCharsets.UTF_8);

            HttpRequest transactionRequest = new HttpRequest();
            transactionRequest.setHttpMethod(HttpMethod.GET);
            transactionRequest.setUrl(
                    processingGetTransactionUrl.replaceAll("/+$", "")
                            + "/" + encodedReference);

            ResponseEntity<String> transactionResponse =
                    httpServiceEngine.makeHttpCall(transactionRequest);

            if (transactionResponse == null
                    || !transactionResponse.getStatusCode().is2xxSuccessful()
                    || transactionResponse.getBody() == null
                    || transactionResponse.getBody().isBlank()) {

                log.error("Could not retrieve transaction for cancellation");
                message = "We could not verify this transaction. Please check its status in the application.";
                return cancellationPage(message);
            }

            // 2. Read paymentStatus and stripeSessionId from the transaction JSON.
            JsonNode transaction =
                    objectMapper.readTree(transactionResponse.getBody());

            String paymentStatus = transaction.path("paymentStatus")
                    .asText("").trim();

            String stripeSessionId = transaction.path("stripeSessionId")
                    .asText("").trim();

            log.info("Cancellation transaction status: {}", paymentStatus);

            // Do not expire a transaction that has already completed.
            if ("SUCCESS".equalsIgnoreCase(paymentStatus)
                    || "COMPLETED".equalsIgnoreCase(paymentStatus)
                    || "PAID".equalsIgnoreCase(paymentStatus)) {

                message = "Your payment has already been completed. Please check your transaction status.";
                return cancellationPage(message);
            }

            if ("FAILED".equalsIgnoreCase(paymentStatus)) {
                message = "This transaction is already marked as failed.";
                return cancellationPage(message);
            }

            // Only pending transactions are eligible for an expiration request.
            if (!"PENDING".equalsIgnoreCase(paymentStatus)) {
                log.warn("Skipping expiration for unexpected payment status: {}",
                        paymentStatus);
                message = "Your transaction is being checked. Please verify its status in the application.";
                return cancellationPage(message);
            }

            if (!stripeSessionId.matches("cs_(test|live)_[A-Za-z0-9]+")) {
                log.error("Transaction does not contain a valid Stripe Checkout Session ID");
                message = "Checkout session details are unavailable. Please contact support.";
                return cancellationPage(message);
            }

            // 3. Ask Stripe Provider Service to expire the Checkout Session.
            String baseUrl = stripeExpireSessionUrl.replaceAll("/+$", "");
            String expireUrl = baseUrl + "/"
                    + stripeSessionId + "/expire";

            HttpHeaders headers = new HttpHeaders();
            headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));

            HttpRequest expireRequest = new HttpRequest();
            expireRequest.setHttpMethod(HttpMethod.POST);
            expireRequest.setUrl(expireUrl);
            expireRequest.setHttpHeaders(headers);

            log.info("Requesting Stripe Checkout Session expiration");

            ResponseEntity<String> expireResponse =
                    httpServiceEngine.makeHttpCall(expireRequest);

            if (expireResponse == null
                    || !expireResponse.getStatusCode().is2xxSuccessful()
                    || expireResponse.getBody() == null
                    || expireResponse.getBody().isBlank()) {

                log.error("Stripe Provider did not confirm session expiration");
                message = "Cancellation received. We could not confirm the Checkout session yet. Please check your transaction status.";
                return cancellationPage(message);
            }

            // 4. Stripe Provider response contains the Stripe session status.
            JsonNode expireResult =
                    objectMapper.readTree(expireResponse.getBody());

            String stripeStatus = expireResult.path("status").asText("");

            log.info("Stripe Checkout Session status after expiration request: {}",
                    stripeStatus);

            if ("expired".equalsIgnoreCase(stripeStatus)) {
                message = "Your Checkout session has been cancelled. Payment status will be updated after Stripe confirms the event.";
            } else if ("complete".equalsIgnoreCase(stripeStatus)) {
                message = "The Checkout session is already complete. Please check your payment status.";
            } else {
                message = "Cancellation received. Please check your transaction status.";
            }

        } catch (Exception e) {
            log.error("Error while processing Stripe cancellation", e);
            message = "Cancellation received, but payment verification is still pending. Please check your transaction status.";
        }

        return cancellationPage(message);
    }

    private ResponseEntity<String> cancellationPage(String message) {

        String safeMessage = message
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>Payment Cancelled</title>
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                </head>
                <body style="font-family:Arial;text-align:center;padding:80px 20px;background:#f5f7fa;">
                    <div style="background:white;padding:40px;border-radius:12px;max-width:450px;margin:auto;box-shadow:0 3px 15px #ddd;">
                        <h2 style="color:#d9534f;">Payment Cancelled</h2>
                        <p>%s</p>
                        <p>You can return to the application and check your transaction status.</p>
                    </div>
                </body>
                </html>
                """.formatted(safeMessage);

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(html);
    }

    // Existing verification by merchant transaction reference.

    @GetMapping(
            value = "/payment-verification/{merchantTxnReference}",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> verifyPayment(
            @PathVariable String merchantTxnReference) {

        log.info(
                "Verifying payment status for reference: {}",
                merchantTxnReference);

        try {

            String encodedReference =
                    URLEncoder.encode(
                            merchantTxnReference,
                            StandardCharsets.UTF_8);

            HttpRequest request = new HttpRequest();

            request.setHttpMethod(HttpMethod.GET);

            request.setUrl(
                    processingGetTransactionUrl + "/"
                            + encodedReference);

            ResponseEntity<String> response =
                    httpServiceEngine.makeHttpCall(request);

            if (response == null) {

                return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                        .body("""
                                {"status":"ERROR","message":"Unable to verify payment"}
                                """);
            }

            return ResponseEntity.status(response.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(response.getBody());

        } catch (Exception e) {

            log.error(
                    "Payment verification failed for reference: {}",
                    merchantTxnReference,
                    e);

            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("""
                            {"status":"ERROR","message":"Payment verification service unavailable"}
                            """);
        }
    }

    // New verification endpoint using Stripe Checkout Session ID.

    @GetMapping(
            value = "/payment-verification/by-session/{stripeSessionId}",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> verifyPaymentBySession(
            @PathVariable String stripeSessionId) {

        log.info("Verifying payment using Stripe Session ID");

        try {

            String encodedSessionId =
                    URLEncoder.encode(
                            stripeSessionId,
                            StandardCharsets.UTF_8);

            HttpRequest request = new HttpRequest();

            request.setHttpMethod(HttpMethod.GET);

            request.setUrl(
                    processingGetTransactionUrl
                            + "/by-session/"
                            + encodedSessionId);

            ResponseEntity<String> response =
                    httpServiceEngine.makeHttpCall(request);

            if (response == null) {

                return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                        .body("""
                                {"status":"ERROR","message":"Unable to verify payment"}
                                """);
            }

            return ResponseEntity.status(response.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(response.getBody());

        } catch (Exception e) {

            log.error("Payment verification by session failed", e);

            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("""
                            {"status":"ERROR","message":"Payment verification service unavailable"}
                            """);
        }
    }
}
