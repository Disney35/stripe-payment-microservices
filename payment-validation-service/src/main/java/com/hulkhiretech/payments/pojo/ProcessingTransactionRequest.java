
package com.hulkhiretech.payments.pojo;

import java.math.BigDecimal;

import lombok.Data;

@Data
public class ProcessingTransactionRequest {

    private String merchantTxnReference;

    private String endUserID;

    private String stripeSessionId;

    private BigDecimal amount;

    private String currency;
    
    private String paymentStatus;
}
