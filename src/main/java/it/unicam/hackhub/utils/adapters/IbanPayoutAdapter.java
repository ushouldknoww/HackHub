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

/** Simulated SEPA transfer for local development: no money is moved. */
@Component
@Profile("local")
public class IbanPayoutAdapter implements IPayoutAdapter {

    private static final Logger log = LoggerFactory.getLogger(IbanPayoutAdapter.class);

    @Override
    public PayoutMethod supports() {
        return PayoutMethod.IBAN;
    }

    @Override
    public PaymentResult transfer(BigDecimal amount, String destination) {
        if (destination == null || destination.isBlank()) {
            return PaymentResult.fail("Destination IBAN is missing");
        }
        log.info("[SIMULATED] SEPA transfer of {} EUR to IBAN {}", amount, IPayoutAdapter.mask(destination));
        return PaymentResult.ok("TRX-IBAN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));
    }
}
