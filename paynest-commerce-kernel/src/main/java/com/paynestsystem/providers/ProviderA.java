package com.paynestsystem.providers;

import com.paynestsystem.config.RoutingConfig;

/**
 * Upstream processor A: the cheap rail for small payments, serving the banks
 * listed for {@link RoutingConfig#PROVIDER_A}. Behaviour comes from
 * {@link BasePaymentProvider}; what makes A "A" is its id and its supported banks.
 */
public class ProviderA extends BasePaymentProvider {

    public ProviderA() {
        this(RoutingConfig.defaults());
    }

    public ProviderA(RoutingConfig config) {
        super(RoutingConfig.PROVIDER_A, config);
    }
}
