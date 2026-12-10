package com.euroflow.events;

final class EventValidation {

    private EventValidation() {
    }

    static void requireText(
            String value,
            String field,
            int maximumLength) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    field + " is required"
            );
        }

        if (value.length() > maximumLength) {
            throw new IllegalArgumentException(
                    field + " exceeds maximum length"
            );
        }
    }

    static void requirePositiveQuantity(int quantity) {

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be greater than zero"
            );
        }
    }
}
