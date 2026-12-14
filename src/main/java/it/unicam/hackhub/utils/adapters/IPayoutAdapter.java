package it.unicam.hackhub.utils.adapters;

import it.unicam.hackhub.model.dto.requestdto.PaymentResult;
import it.unicam.hackhub.model.enums.PayoutMethod;

import java.math.BigDecimal;

public interface IPayoutAdapter {

    PayoutMethod supports();

    PaymentResult transfer(BigDecimal amount, String destination);

    /** Keeps only the last four characters of an account reference, so logs never contain full payout details. */
    static String mask(String destination) {
        if (destination == null || destination.length() <= 4) {
            return "****";
        }
        return "****" + destination.substring(destination.length() - 4);
    }
}
