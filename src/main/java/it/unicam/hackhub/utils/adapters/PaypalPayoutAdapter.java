package it.unicam.hackhub.utils.adapters;

import it.unicam.hackhub.model.dto.requestdto.PaymentResult;
import it.unicam.hackhub.model.enums.PayoutMethod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

/** Simulated PayPal payout for local development: no money is moved. */
@Component
@Profile("local")
public class PaypalPayoutAdapter implements IPayoutAdapter {

    private static final Logger log = LoggerFactory.getLogger(PaypalPayoutAdapter.class);

    @Override
    public PayoutMethod supports() {
        return PayoutMethod.PAYPAL;
    }

    @Override
    public PaymentResult transfer(BigDecimal amount, String destination) {
        if (destination == null || !destination.contains("@")) {
            return PaymentResult.fail("Invalid PayPal email address");
        }
        log.info("[SIMULATED] PayPal payout of {} EUR to account {}", amount, IPayoutAdapter.mask(destination));
        return PaymentResult.ok("PAYPAL-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT));
    }
}
