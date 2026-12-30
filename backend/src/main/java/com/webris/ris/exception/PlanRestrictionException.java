package com.webris.ris.exception;

/** Thrown when a center's plan does not allow an action (expired, suspended or over its limit). */
public class PlanRestrictionException extends RuntimeException {
    public PlanRestrictionException(String message) {
        super(message);
    }
}
