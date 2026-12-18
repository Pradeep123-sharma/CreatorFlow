package com.autodm.service;

import java.util.Objects;
import java.util.Optional;

public record EntitlementResult<T>(Status status, Optional<T> value) {

    public EntitlementResult {
        Objects.requireNonNull(status);
        Objects.requireNonNull(value);
        if ((status == Status.AVAILABLE) != value.isPresent()) {
            throw new IllegalArgumentException("Only available entitlement results contain a value");
        }
    }

    public static <T> EntitlementResult<T> available(T value) {
        return new EntitlementResult<>(Status.AVAILABLE, Optional.of(Objects.requireNonNull(value)));
    }

    public static <T> EntitlementResult<T> unavailable(Status status) {
        if (status == Status.AVAILABLE) {
            throw new IllegalArgumentException("Available results require a value");
        }
        return new EntitlementResult<>(status, Optional.empty());
    }

    public enum Status {
        AVAILABLE,
        NO_ACTIVE_SUBSCRIPTION,
        MISSING_ENTITLEMENT,
        TYPE_MISMATCH
    }
}
