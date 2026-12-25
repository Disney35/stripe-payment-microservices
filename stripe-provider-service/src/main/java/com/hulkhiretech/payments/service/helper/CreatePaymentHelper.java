
package com.hulkhiretech.payments.service.helper;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import com.hulkhiretech.payments.constant.Constant;
import com.hulkhiretech.payments.constant.ErrorCodeEnum;
import com.hulkhiretech.payments.exception.StripeProviderException;
import com.hulkhiretech.payments.http.HttpRequest;
import com.hulkhiretech.payments.pojo.CreatePaymentReq;
import com.hulkhiretech.payments.pojo.LineItem;
import com.hulkhiretech.payments.stripe.CheckoutSessionResponse;
import com.hulkhiretech.payments.stripe.StripeError;
import com.hulkhiretech.payments.stripe.StripeErrorResponse;
import com.hulkhiretech.payments.utl.JsonUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class CreatePaymentHelper {

    @Value("${stripe.api.key}")
    private String stripeApiKey;

    @Value("${stripe.create.session.url}")
    private String stripeCreateSessionUrl;

    private final JsonUtil jsonUtil;

    public HttpRequest prepareStripeCreateSessionRequest(
            CreatePaymentReq createPaymentReq) {

        HttpHeaders httpHeaders = new HttpHeaders();

        httpHeaders.setBasicAuth(stripeApiKey, "");

        httpHeaders.setContentType(
                MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> formUrlEncodedData =
                prepareFormUrlEncodedData(createPaymentReq);

        log.info("Prepared Stripe Checkout Session request");

        HttpRequest httpRequest = new HttpRequest();

        httpRequest.setHttpMethod(HttpMethod.POST);

        httpRequest.setUrl(stripeCreateSessionUrl);

        httpRequest.setHttpHeaders(httpHeaders);

        httpRequest.setRequestData(formUrlEncodedData);

        // Never log Stripe API keys or Authorization headers.

        return httpRequest;
    }

    // Add Stripe Checkout Session ID placeholder.
    // This happens inside Stripe Provider, after the original
    // success URL has passed Validation Service URL validation.

    private static String prepareSuccessUrl(String originalSuccessUrl) {

        if (originalSuccessUrl == null
                || originalSuccessUrl.isBlank()) {

            throw new IllegalArgumentException(
                    "Stripe success URL is required");
        }

        return UriComponentsBuilder
                .fromUriString(originalSuccessUrl)
                .replaceQueryParam(
                        "session_id",
                        "{CHECKOUT_SESSION_ID}")
                .build()
                .toUriString();
    }

    // UPDATED: Add merchant transaction reference to cancel URL.

    private static String prepareCancelUrl(
            String originalCancelUrl,
            String merchantTxnRef) {

        if (originalCancelUrl == null
                || originalCancelUrl.isBlank()) {

            throw new IllegalArgumentException(
                    "Stripe cancel URL is required");
        }

        if (merchantTxnRef == null
                || merchantTxnRef.isBlank()) {

            throw new IllegalArgumentException(
                    "Merchant transaction reference is required");
        }

        return UriComponentsBuilder
                .fromUriString(originalCancelUrl)
                .replaceQueryParam(
                        "merchantTxnRef",
                        merchantTxnRef)
                .build()
                .toUriString();
    }

    public static MultiValueMap<String, String> prepareFormUrlEncodedData(
            CreatePaymentReq request) {

        MultiValueMap<String, String> formUrlEncodedData =
                new LinkedMultiValueMap<>();

        // Checkout mode

        formUrlEncodedData.add(
                Constant.CREATE_SESSION_MODE,
                Constant.CREATE_SESSION_MODE_PAYMENT);

        // Success URL with Stripe Checkout Session ID placeholder

        String successUrl =
                prepareSuccessUrl(request.getSuccessUrl());

        formUrlEncodedData.add(
                Constant.CREATE_SESSION_SUCCESS_URL,
                successUrl);

        // UPDATED: Cancel URL with merchant transaction reference

        String cancelUrl =
                prepareCancelUrl(
                        request.getCancelUrl(),
                        request.getMerchantTxnRef());

        formUrlEncodedData.add(
                Constant.CREATE_SESSION_CANCEL_URL,
                cancelUrl);

        // Stripe Checkout metadata

        boolean merchantTxnRefPresent =
                request.getMerchantTxnRef() != null
                && !request.getMerchantTxnRef().isBlank();

        boolean endUserIDPresent =
                request.getEndUserID() != null
                && !request.getEndUserID().isBlank();

        log.info(
                "STRIPE METADATA DIAGNOSTIC: merchantTxnRef present={}, endUserID present={}",
                merchantTxnRefPresent,
                endUserIDPresent);

        if (merchantTxnRefPresent) {

            formUrlEncodedData.add(
                    "metadata[merchantTxnRef]",
                    request.getMerchantTxnRef());
        }

        if (endUserIDPresent) {

            formUrlEncodedData.add(
                    "metadata[endUserID]",
                    request.getEndUserID());
        }

        // Line items

        if (request.getLineItems() != null
                && !request.getLineItems().isEmpty()) {

            for (int i = 0; i < request.getLineItems().size(); i++) {

                LineItem item = request.getLineItems().get(i);

                String baseKey =
                        Constant.LINE_ITEMS
                        + Constant.OPEN_BRACKET
                        + i
                        + Constant.CLOSE_BRACKET;

                // Quantity

                formUrlEncodedData.add(
                        baseKey
                        + Constant.OPEN_BRACKET
                        + Constant.QUANTITY
                        + Constant.CLOSE_BRACKET,
                        String.valueOf(item.getQuantity()));

                // Currency

                formUrlEncodedData.add(
                        baseKey
                        + Constant.OPEN_BRACKET
                        + Constant.PRICE_DATA
                        + Constant.CLOSE_BRACKET
                        + Constant.OPEN_BRACKET
                        + Constant.CURRENCY
                        + Constant.CLOSE_BRACKET,
                        item.getCurrency());

                // Unit amount

                formUrlEncodedData.add(
                        baseKey
                        + Constant.OPEN_BRACKET
                        + Constant.PRICE_DATA
                        + Constant.CLOSE_BRACKET
                        + Constant.OPEN_BRACKET
                        + Constant.UNIT_AMOUNT
                        + Constant.CLOSE_BRACKET,
                        String.valueOf(item.getUnitAmount()));

                // Product name

                formUrlEncodedData.add(
                        baseKey
                        + Constant.OPEN_BRACKET
                        + Constant.PRICE_DATA
                        + Constant.CLOSE_BRACKET
                        + Constant.OPEN_BRACKET
                        + Constant.PRODUCT_DATA
                        + Constant.CLOSE_BRACKET
                        + Constant.OPEN_BRACKET
                        + Constant.NAME
                        + Constant.CLOSE_BRACKET,
                        item.getProductName());
            }
        }

        return formUrlEncodedData;
    }

    public CheckoutSessionResponse processStripeResponse(
            ResponseEntity<String> httpResponse) {

        if (httpResponse == null) {

            log.error("Stripe API returned a null HTTP response");

            throw new StripeProviderException(
                    ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorCode(),
                    ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorMessage(),
                    HttpStatus.BAD_GATEWAY);
        }

        // Successful Stripe response

        if (httpResponse.getStatusCode().is2xxSuccessful()) {

            log.info(
                    "Stripe API returned successful HTTP status: {}",
                    httpResponse.getStatusCode());

            CheckoutSessionResponse checkoutSession =
                    jsonUtil.convertJsonToObject(
                            httpResponse.getBody(),
                            CheckoutSessionResponse.class);

            if (checkoutSession != null
                    && checkoutSession.getId() != null
                    && checkoutSession.getUrl() != null
                    && !checkoutSession.getUrl().isBlank()) {

                log.info(
                        "Stripe Checkout Session created successfully");

                return checkoutSession;
            }

            log.error(
                    "Stripe returned an invalid Checkout Session response");
        }

        // Stripe error response

        if (httpResponse.getStatusCode().is4xxClientError()
                || httpResponse.getStatusCode().is5xxServerError()) {

            log.error(
                    "Stripe API request failed. HTTP status: {}",
                    httpResponse.getStatusCode());

            StripeErrorResponse stripeErrorResponse =
                    jsonUtil.convertJsonToObject(
                            httpResponse.getBody(),
                            StripeErrorResponse.class);

            if (stripeErrorResponse != null
                    && stripeErrorResponse.getError() != null) {

                StripeError error =
                        stripeErrorResponse.getError();

                String stripeErrorMessage =
                        prepareStripeErrorMessage(stripeErrorResponse);

                log.error(
                        "Stripe API error. Type: {}, Code: {}, Message: {}",
                        error.getType(),
                        error.getCode(),
                        error.getMessage());

                throw new StripeProviderException(
                        ErrorCodeEnum.STRIPE_API_ERROR.getErrorCode(),
                        stripeErrorMessage,
                        HttpStatus.valueOf(
                                httpResponse.getStatusCode().value()));
            }

            log.error(
                    "Stripe returned an unrecognized error response");
        }

        // Invalid Stripe response

        throw new StripeProviderException(
                ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorCode(),
                ErrorCodeEnum.INVALID_STRIPE_RESPONSE.getErrorMessage(),
                HttpStatus.BAD_GATEWAY);
    }

    private String prepareStripeErrorMessage(
            StripeErrorResponse stripeErrorResponse) {

        StripeError error = stripeErrorResponse.getError();

        return Stream.of(
                error.getType(),
                error.getMessage(),
                error.getParam(),
                error.getCode())
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .collect(Collectors.joining(" | "));
    }
}
