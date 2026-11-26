package com.tomatomall.cache;

import java.io.Serializable;

/**
 * Sentinel marker cached in L1/L2 when a queried entity does not exist in DB (anti-penetration).
 */
public class NullCacheValue implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final NullCacheValue INSTANCE = new NullCacheValue();

    private String marker = "NULL";

    public NullCacheValue() {
    }

    public String getMarker() {
        return marker;
    }

    public void setMarker(String marker) {
        this.marker = marker;
    }
}
