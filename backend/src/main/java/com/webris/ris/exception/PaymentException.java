package com.webris.ris.exception;

/** A payment step could not be done (Razorpay refused, not set up, bad reference). The message is shown to the user. */
public class PaymentException extends RuntimeException {
    public PaymentException(String message) {
        super(message);
    }
}
