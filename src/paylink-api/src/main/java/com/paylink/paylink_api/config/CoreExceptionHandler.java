package com.paylink.paylink_api.config;

import com.paylink.paylink_api.wallet.InsufficientFundsException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps core-domain errors to HTTP. Not-found / bad-request / conflict are handled by PaymentExceptionHandler. */
@RestControllerAdvice
public class CoreExceptionHandler {

    @ExceptionHandler(InsufficientFundsException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public Map<String, String> insufficientFunds(InsufficientFundsException ex) {
        return Map.of("error", ex.getMessage());
    }
}
