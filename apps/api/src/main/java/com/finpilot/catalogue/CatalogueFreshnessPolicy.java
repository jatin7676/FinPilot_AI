package com.finpilot.catalogue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.finpilot.catalogue.CatalogueDtos.DataStatus;

public final class CatalogueFreshnessPolicy {
    private CatalogueFreshnessPolicy() {}

    public static DataStatus status(boolean synthetic, Instant observedAt, Instant now) {
        if (synthetic) return DataStatus.SAMPLE;
        if (observedAt == null) return DataStatus.MISSING;
        return observedAt.isBefore(now.minus(30, ChronoUnit.DAYS)) ? DataStatus.STALE : DataStatus.CURRENT;
    }
}
