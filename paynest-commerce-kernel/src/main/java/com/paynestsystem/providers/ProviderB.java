package com.paynestsystem.providers;

import com.paynestsystem.config.RoutingConfig;

/**
 * Upstream processor B: broader bank coverage and the rail for large payments,
 * serving the banks listed for {@link RoutingConfig#PROVIDER_B}.
 */
public class ProviderB extends BasePaymentProvider {

    public ProviderB() {
        this(RoutingConfig.defaults());
    }

    public ProviderB(RoutingConfig config) {
        super(RoutingConfig.PROVIDER_B, config);
    }
}
