
package com.hulkhiretech.payments.pojo;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(
    description = "Request payload to create a Stripe checkout session."
)
public class CreatePaymentReq {

    @Schema(
        description = "URL to redirect the user after successful payment.",
        example = "https://example.com/success"
    )
    private String successUrl;

    @Schema(
        description = "URL to redirect the user if they cancel payment.",
        example = "https://example.com/cancel"
    )
    private String cancelUrl;

    @Schema(
        description = "Original merchant transaction reference.",
        example = "TXN123456789"
    )
    private String merchantTxnRef;

    @Schema(
        description = "End user identifier.",
        example = "USER123"
    )
    private String endUserID;

    @Schema(
        description = "List of items to be charged."
    )
    private List<LineItem> lineItems;
}
