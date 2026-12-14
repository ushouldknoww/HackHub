package it.unicam.hackhub.utils;

import it.unicam.hackhub.model.dto.requestdto.PaymentResult;
import it.unicam.hackhub.model.enums.PayoutMethod;
import it.unicam.hackhub.model.valueobjs.PayoutAccountRef;
import it.unicam.hackhub.utils.adapters.IPayoutAdapter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Routes a prize payout to the adapter registered for the team's payout method.
 * Adapters are profile-specific: the local profile registers simulated ones, while the postgres
 * profile registers none, so payouts fail explicitly until a real provider is integrated.
 */
@Service
public class PaymentService implements IPaymentService {

    private final Map<PayoutMethod, IPayoutAdapter> adapters = new EnumMap<>(PayoutMethod.class);

    public PaymentService(ObjectProvider<IPayoutAdapter> availableAdapters) {
        availableAdapters.orderedStream().forEach(adapter -> adapters.put(adapter.supports(), adapter));
    }

    @Override
    public PaymentResult transfer(BigDecimal amount, PayoutAccountRef destination) {
        if (amount == null || amount.signum() <= 0) {
            return PaymentResult.fail("The payout amount must be greater than zero");
        }
        if (destination == null || destination.getMethod() == null || destination.getValue() == null) {
            return PaymentResult.fail("Payout destination is missing or incomplete");
        }
        IPayoutAdapter adapter = adapters.get(destination.getMethod());
        if (adapter == null) {
            return PaymentResult.fail("No payout provider is configured for method " + destination.getMethod());
        }
        return adapter.transfer(amount, destination.getValue());
    }
}
