
package com.hulkhiretech.payments.service.impl;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.hulkhiretech.payments.cache.ValidatorRuleCacheV2;
import com.hulkhiretech.payments.constant.ErrorCodeEnum;
import com.hulkhiretech.payments.constant.ValidatorRuleEnum;
import com.hulkhiretech.payments.exception.PaymentValidationException;
import com.hulkhiretech.payments.http.HttpRequest;
import com.hulkhiretech.payments.http.HttpServiceEngine;
import com.hulkhiretech.payments.pojo.PaymentRequest;
import com.hulkhiretech.payments.pojo.PaymentResponse;
import com.hulkhiretech.payments.pojo.ProcessingTransactionRequest;
import com.hulkhiretech.payments.service.helper.StripeProviderHelper;
import com.hulkhiretech.payments.service.interfaces.BusinessValidator;
import com.hulkhiretech.payments.service.interfaces.PaymentService;
import com.hulkhiretech.payments.stripeprovider.SPPaymentResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final ApplicationContext applicationContext;

    private final ValidatorRuleCacheV2 validatorRuleCache;

    private final StripeProviderHelper stripeProviderHelper;

    private final HttpServiceEngine httpServiceEngine;

    @Value("${payment.processing.createTransactionUrl}")
    private String processingServiceUrl;

    @Override
    public PaymentResponse validateAndCreatePayment(
            PaymentRequest paymentRequest) {

        log.info("Validating and creating payment");

        // STEP 1: Execute configured business validations

        List<String> validatorRules =
                validatorRuleCache.getValidatorRules();

        if (validatorRules == null || validatorRules.isEmpty()) {

            log.error("No validator rules configured");

            throw new PaymentValidationException(
                    ErrorCodeEnum.NO_VALIDATION_RULES_CONFIGURED.getErrorCode(),
                    ErrorCodeEnum.NO_VALIDATION_RULES_CONFIGURED.getErrorMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }

        for (String rule : validatorRules) {

            log.info("Applying validation rule: {}", rule);

            Optional<Class<? extends BusinessValidator>> validatorClass =
                    ValidatorRuleEnum.getValidatorClassByRule(rule.trim());

            if (!validatorClass.isPresent()) {

                log.warn("No validator found for rule: {}", rule);

                continue;
            }

            BusinessValidator validator =
                    applicationContext.getBean(validatorClass.get());

            if (validator == null) {

                log.warn(
                        "No bean found for validator: {}",
                        validatorClass.get().getName());

                continue;
            }

            validator.validate(paymentRequest);
        }

        log.info("All payment validations passed");

        // STEP 2: Validate total payment amount
        // payment.amount is in rupees.
        // lineItems.unitAmount is in paise.

        BigInteger totalLineItemsPaise =
                paymentRequest.getPayment()
                        .getLineItems()
                        .stream()
                        .map(item ->
                                BigInteger.valueOf(item.getUnitAmount())
                                        .multiply(
                                                BigInteger.valueOf(
                                                        item.getQuantity())))
                        .reduce(BigInteger.ZERO, BigInteger::add);

        BigInteger expectedAmountPaise =
                BigInteger.valueOf(
                        paymentRequest.getPayment().getAmount())
                        .multiply(BigInteger.valueOf(100));

        if (!totalLineItemsPaise.equals(expectedAmountPaise)) {

            log.error(
                    "Payment amount mismatch. Expected paise: {}, Line item total paise: {}",
                    expectedAmountPaise,
                    totalLineItemsPaise);

            throw new PaymentValidationException(
                    "PAYMENT_AMOUNT_MISMATCH",
                    "Payment amount does not match the total of line items",
                    HttpStatus.BAD_REQUEST);
        }

        log.info("Payment amount validation successful");

        // STEP 3: Prepare PENDING transaction
        // Stripe Session ID is not available yet.
        // Stripe Provider will attach it after creating the session.

        ProcessingTransactionRequest transaction =
                new ProcessingTransactionRequest();

        transaction.setMerchantTxnReference(
                paymentRequest.getPayment().getMerchantTxnRef());

        transaction.setEndUserID(
                paymentRequest.getUser().getEndUserID());

        transaction.setPaymentStatus("PENDING");

        // Store amount in rupees.

        transaction.setAmount(
                BigDecimal.valueOf(
                        paymentRequest.getPayment().getAmount()));

        transaction.setCurrency(
                paymentRequest.getPayment().getCurrency());

        // STEP 4: Save transaction BEFORE calling Stripe Provider

        HttpRequest processingRequest = new HttpRequest();

        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(MediaType.APPLICATION_JSON);

        processingRequest.setHttpMethod(HttpMethod.POST);

        processingRequest.setUrl(processingServiceUrl);

        processingRequest.setHttpHeaders(headers);

        processingRequest.setRequestData(transaction);

        log.info(
                "Creating PENDING transaction before Stripe call. Reference: {}",
                transaction.getMerchantTxnReference());

        ResponseEntity<String> processingResponse =
                httpServiceEngine.makeHttpCall(processingRequest);

        if (processingResponse == null
                || !processingResponse.getStatusCode().is2xxSuccessful()) {

            log.error(
                    "Payment Processing Service did not accept transaction. Reference: {}",
                    transaction.getMerchantTxnReference());

            throw new PaymentValidationException(
                    ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE.getErrorCode(),
                    ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE.getErrorMessage(),
                    HttpStatus.BAD_GATEWAY);
        }

        log.info(
                "PENDING transaction saved successfully. Reference: {}",
                transaction.getMerchantTxnReference());

        // STEP 5: Create Stripe Checkout Session
        // Processing Service already has the PENDING transaction.
        // Stripe Provider creates the session and attaches its ID
        // using the existing Processing Service PUT endpoint.

        HttpRequest stripeRequest =
                stripeProviderHelper.createHttpRequest(paymentRequest);

        log.info(
                "Calling Stripe Provider. Reference: {}",
                transaction.getMerchantTxnReference());

        ResponseEntity<String> stripeHttpResponse =
                httpServiceEngine.makeHttpCall(stripeRequest);

        SPPaymentResponse stripeResponse =
                stripeProviderHelper.processResponse(stripeHttpResponse);

        // STEP 6: Validate Stripe response fields

        if (stripeResponse == null
                || stripeResponse.getStripeSessionId() == null
                || stripeResponse.getStripeSessionId().isBlank()
                || stripeResponse.getHostedPageUrl() == null
                || stripeResponse.getHostedPageUrl().isBlank()) {

            log.error(
                    "Stripe response does not contain a valid session ID or hosted checkout URL. Reference: {}",
                    transaction.getMerchantTxnReference());

            throw new PaymentValidationException(
                    ErrorCodeEnum.INVALID_STRIPE_PROVIDER_RESPONSE.getErrorCode(),
                    ErrorCodeEnum.INVALID_STRIPE_PROVIDER_RESPONSE.getErrorMessage(),
                    HttpStatus.BAD_GATEWAY);
        }

        log.info(
                "Stripe Checkout Session created successfully. Reference: {}",
                transaction.getMerchantTxnReference());

        // STEP 7: Return Stripe hosted checkout URL

        PaymentResponse paymentResponse =
                new PaymentResponse();

        paymentResponse.setHostedPageUrl(
                stripeResponse.getHostedPageUrl());

        log.info(
                "Payment checkout URL generated successfully. Reference: {}",
                transaction.getMerchantTxnReference());

        return paymentResponse;
    }
}