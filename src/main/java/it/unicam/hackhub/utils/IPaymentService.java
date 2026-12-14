package it.unicam.hackhub.utils;

import it.unicam.hackhub.model.dto.requestdto.PaymentResult;
import it.unicam.hackhub.model.valueobjs.PayoutAccountRef;

import java.math.BigDecimal;

public interface IPaymentService {

    PaymentResult transfer(BigDecimal amount, PayoutAccountRef destination);
}
