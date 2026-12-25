
package com.hulkhiretech.payments.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.hulkhiretech.payments.entity.PaymentTransaction;

public interface PaymentTransactionRepository
        extends JpaRepository<PaymentTransaction, Long> {

    Optional<PaymentTransaction> findByMerchantTxnReference(String merchantTxnReference);

    Optional<PaymentTransaction> findByStripeSessionId(String stripeSessionId);
}
