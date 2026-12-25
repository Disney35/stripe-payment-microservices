
package com.hulkhiretech.payments.service.helper;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.hulkhiretech.payments.constant.ErrorCodeEnum;
import com.hulkhiretech.payments.exception.PaymentValidationException;
import com.hulkhiretech.payments.http.HttpRequest;
import com.hulkhiretech.payments.pojo.PaymentRequest;
import com.hulkhiretech.payments.stripeprovider.LineItem;
import com.hulkhiretech.payments.stripeprovider.SPCreatePaymentReq;
import com.hulkhiretech.payments.stripeprovider.SPErrorResponse;
import com.hulkhiretech.payments.stripeprovider.SPPaymentResponse;
import com.hulkhiretech.payments.util.JsonUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class StripeProviderHelper {

    private final JsonUtil jsonUtil;

    @Value("${stripe.provider.createPaymentUrl}")
    private String createStripeProviderPaymentUrl;

    public HttpRequest createHttpRequest(PaymentRequest paymentRequest) {

        log.info("Preparing Stripe Provider payment request");

        SPCreatePaymentReq spReq = new SPCreatePaymentReq();

        // STEP 1: Preserve the original validated success URL.
        spReq.setSuccessUrl(
                paymentRequest.getPayment().getSuccessUrl());

        // STEP 2: Preserve the original cancel URL.
        spReq.setCancelUrl(
                paymentRequest.getPayment().getCancelUrl());

        // STEP 3: Map merchant transaction reference.
        spReq.setMerchantTxnRef(
                paymentRequest.getPayment().getMerchantTxnRef());

        // STEP 4: Map end user ID.
        spReq.setEndUserID(
                paymentRequest.getUser().getEndUserID());

        // STEP 5: Map line items.
        if (paymentRequest.getPayment().getLineItems() != null
                && !paymentRequest.getPayment()
                        .getLineItems().isEmpty()) {

            List<LineItem> spLineItems =
                    paymentRequest.getPayment()
                            .getLineItems()
                            .stream()
                            .map(li -> {

                                LineItem item = new LineItem();

                                item.setCurrency(li.getCurrency());

                                item.setProductName(li.getProductName());

                                item.setUnitAmount(
                                        li.getUnitAmount() == null
                                                ? 0
                                                : li.getUnitAmount());

                                item.setQuantity(
                                        li.getQuantity() == null
                                                ? 0
                                                : li.getQuantity());

                                return item;
                            })
                            .collect(Collectors.toList());

            spReq.setLineItems(spLineItems);
        }

        // STEP 6: Prepare HTTP request.
        HttpRequest httpRequest = new HttpRequest();

        httpRequest.setHttpHeaders(new HttpHeaders());

        httpRequest.setHttpMethod(HttpMethod.POST);

        httpRequest.setUrl(createStripeProviderPaymentUrl);

        httpRequest.setRequestData(spReq);

        log.info(
                "Stripe Provider request prepared. Merchant reference: {}",
                spReq.getMerchantTxnRef());

        return httpRequest;
    }

    public SPPaymentResponse processResponse(
            ResponseEntity<String> httpResponse) {

        if (httpResponse == null) {

            log.error("Stripe Provider returned null response");

            throw new PaymentValidationException(
                    ErrorCodeEnum.INVALID_STRIPE_PROVIDER_RESPONSE.getErrorCode(),
                    ErrorCodeEnum.INVALID_STRIPE_PROVIDER_RESPONSE.getErrorMessage(),
                    HttpStatus.BAD_GATEWAY);
        }

        // Successful response.
        if (httpResponse.getStatusCode().is2xxSuccessful()) {

            log.info(
                    "Stripe Provider returned HTTP status: {}",
                    httpResponse.getStatusCode());

            SPPaymentResponse paymentResponse =
                    jsonUtil.convertJsonToObject(
                            httpResponse.getBody(),
                            SPPaymentResponse.class);

            if (paymentResponse != null
                    && paymentResponse.getHostedPageUrl() != null
                    && !paymentResponse.getHostedPageUrl().isBlank()
                    && paymentResponse.getStripeSessionId() != null
                    && !paymentResponse.getStripeSessionId().isBlank()) {

                log.info("Valid Stripe Checkout response received");

                return paymentResponse;
            }

            log.error("Invalid Stripe Provider successful response");
        }

        // Error response.
        if (httpResponse.getStatusCode().is4xxClientError()
                || httpResponse.getStatusCode().is5xxServerError()) {

            log.error(
                    "Stripe Provider failed with HTTP status: {}",
                    httpResponse.getStatusCode());

            SPErrorResponse stripeError =
                    jsonUtil.convertJsonToObject(
                            httpResponse.getBody(),
                            SPErrorResponse.class);

            if (stripeError != null) {

                throw new PaymentValidationException(
                        stripeError.getErrorCode(),
                        stripeError.getErrorMessage(),
                        HttpStatus.valueOf(
                                httpResponse.getStatusCode().value()));
            }
        }

        throw new PaymentValidationException(
                ErrorCodeEnum.INVALID_STRIPE_PROVIDER_RESPONSE.getErrorCode(),
                ErrorCodeEnum.INVALID_STRIPE_PROVIDER_RESPONSE.getErrorMessage(),
                HttpStatus.BAD_GATEWAY);
    }
}
