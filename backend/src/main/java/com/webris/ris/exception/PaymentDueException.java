package com.webris.ris.exception;

/** The centre has an overdue invoice, so changes are paused until it is paid. Answered with HTTP 402 and code PAYMENT_DUE. */
public class PaymentDueException extends RuntimeException {
    private final String invoiceNo;

    public PaymentDueException(String message, String invoiceNo) {
        super(message);
        this.invoiceNo = invoiceNo;
    }

    public String getInvoiceNo() {
        return invoiceNo;
    }
}
