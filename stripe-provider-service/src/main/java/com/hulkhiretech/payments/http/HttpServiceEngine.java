
package com.hulkhiretech.payments.http;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import com.hulkhiretech.payments.constant.ErrorCodeEnum;
import com.hulkhiretech.payments.exception.StripeProviderException;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
@RequiredArgsConstructor
public class HttpServiceEngine {

    private final RestClient restClient;

    public ResponseEntity<String> makeHttpCall(HttpRequest httpRequest) {

        log.info(
            "Starting HTTP call. URL: {}, Method: {}",
            httpRequest.getUrl(),
            httpRequest.getHttpMethod()
        );

        try {

            ResponseEntity<String> httpResponse;

            if (httpRequest.getRequestData() == null) {

                httpResponse = restClient
                    .method(httpRequest.getHttpMethod())
                    .uri(httpRequest.getUrl())
                    .headers(headers ->
                        headers.addAll(httpRequest.getHttpHeaders())
                    )
                    .retrieve()
                    .toEntity(String.class);

            } else {

                httpResponse = restClient
                    .method(httpRequest.getHttpMethod())
                    .uri(httpRequest.getUrl())
                    .headers(headers ->
                        headers.addAll(httpRequest.getHttpHeaders())
                    )
                    .body(httpRequest.getRequestData())
                    .retrieve()
                    .toEntity(String.class);
            }

            log.info(
                "HTTP call completed. Status: {}, Response body: {}",
                httpResponse.getStatusCode(),
                httpResponse.getBody()
            );

            return httpResponse;

        } catch (HttpClientErrorException | HttpServerErrorException ex) {

            log.error(
                "HTTP ERROR. URL: {}, Method: {}, Status: {}, Response: {}",
                httpRequest.getUrl(),
                httpRequest.getHttpMethod(),
                ex.getStatusCode(),
                ex.getResponseBodyAsString(),
                ex
            );

            if (ex.getStatusCode() == HttpStatus.SERVICE_UNAVAILABLE
                    || ex.getStatusCode() == HttpStatus.GATEWAY_TIMEOUT) {

                throw new StripeProviderException(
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
                "HTTP CALL FAILED. URL: {}, Method: {}, Exception: {}, Message: {}",
                httpRequest.getUrl(),
                httpRequest.getHttpMethod(),
                ex.getClass().getName(),
                ex.getMessage(),
                ex
            );

            throw new StripeProviderException(
                ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE
                    .getErrorCode(),
                ErrorCodeEnum.ERROR_CONNECTING_TO_EXTERNAL_SERVICE
                    .getErrorMessage(),
                HttpStatus.INTERNAL_SERVER_ERROR
            );
        }
    }

    @PostConstruct
    public void init() {

        log.info(
            "Initializing HttpServiceEngine. RestClient: {}",
            restClient
        );
    }
}
