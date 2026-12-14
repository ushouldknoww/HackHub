package it.unicam.hackhub.utils.adapters;

import it.unicam.hackhub.model.dto.requestdto.PaymentResult;
import it.unicam.hackhub.model.enums.PayoutMethod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/** Simulated Stripe Connect transfer for local development: no money is moved. */
@Component
@Profile("local")
public class StripeAccountPayoutAdapter implements IPayoutAdapter {

    private static final Logger log = LoggerFactory.getLogger(StripeAccountPayoutAdapter.class);

    @Override
    public PayoutMethod supports() {
        return PayoutMethod.STRIPE_ACCOUNT;
    }

    @Override
    public PaymentResult transfer(BigDecimal amount, String destination) {
        if (destination == null || !destination.startsWith("acct_")) {
            return PaymentResult.fail("The Stripe account id must start with 'acct_'");
        }
        log.info("[SIMULATED] Stripe transfer of {} EUR to connected account {}", amount, IPayoutAdapter.mask(destination));
        return PaymentResult.ok("tr_" + UUID.randomUUID().toString().replace("-", "").substring(0, 24));
    }
}
