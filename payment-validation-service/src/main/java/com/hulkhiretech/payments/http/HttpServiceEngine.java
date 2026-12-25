package com.hulkhiretech.payments.http;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import com.hulkhiretech.payments.constant.ErrorCodeEnum;
import com.hulkhiretech.payments.exception.PaymentValidationException;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class HttpServiceEngine {

    /*
     * Direct RestClient.
     * This client does NOT use Eureka or Spring Cloud LoadBalancer.
     * Therefore localhost URLs work directly.
     */
    private final RestClient restClient = RestClient.create();

    @CircuitBreaker(
        name = "payment-validation-service",
        fallbackMethod = "fallbackProcessPayment"
    )
    public ResponseEntity<String> makeHttpCall(HttpRequest httpRequest) {

        log.info("Making HTTP call to: {}", httpRequest.getUrl());

        try {

            RestClient.RequestBodySpec requestSpec = restClient
                    .method(httpRequest.getHttpMethod())
                    .uri(httpRequest.getUrl());

            // Add headers only when available.
            HttpHeaders requestHeaders = httpRequest.getHttpHeaders();

            if (requestHeaders != null) {
                requestSpec.headers(headers ->
                        headers.addAll(requestHeaders));
            }

            // Attach request body only when it is not null.
            // This supports POST requests without a request body.
            if (httpRequest.getRequestData() != null) {

                requestSpec.body(httpRequest.getRequestData());

                log.debug("HTTP request body attached.");

            } else {

                log.debug("No HTTP request body supplied.");

            }

            ResponseEntity<String> httpResponse = requestSpec
                    .retrieve()
                    .toEntity(String.class);

            log.info(
                "HTTP call completed. Status: {}, Response: {}",
                httpResponse.getStatusCode(),
                httpResponse.getBody()
            );

            return httpResponse;

        } catch (HttpClientErrorException | HttpServerErrorException ex) {

            log.error(
                "HTTP error. Status: {}, Response: {}",
                ex.getStatusCode(),
                ex.getResponseBodyAsString(),
                ex
            );

            if (ex.getStatusCode() == HttpStatus.SERVICE_UNAVAILABLE ||
                ex.getStatusCode() == HttpStatus.GATEWAY_TIMEOUT) {

                throw new PaymentValidationException(
                    ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE
                        .getErrorCode(),
                    ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE
                        .getErrorMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR
                );
            }

            return ResponseEntity
                    .status(ex.getStatusCode())
                    .body(ex.getResponseBodyAsString());

        } catch (Exception ex) {

            log.error(
                "Unexpected error while making HTTP call to: {}",
                httpRequest.getUrl(),
                ex
            );

            throw new PaymentValidationException(
                ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE
                    .getErrorCode(),
                ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE
                    .getErrorMessage(),
                HttpStatus.INTERNAL_SERVER_ERROR
            );
        }
    }

    public ResponseEntity<String> fallbackProcessPayment(
            HttpRequest httpRequest,
            Throwable t) {

        log.error(
            "Circuit breaker fallback called. URL: {}, Reason: {}",
            httpRequest.getUrl(),
            t.getMessage(),
            t
        );

        throw new PaymentValidationException(
            ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE
                .getErrorCode(),
            ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE
                .getErrorMessage(),
            HttpStatus.INTERNAL_SERVER_ERROR
        );
    }

    @PostConstruct
    public void init() {
        log.info(
            "HttpServiceEngine initialized with direct RestClient: {}",
            restClient
        );
    }
}
