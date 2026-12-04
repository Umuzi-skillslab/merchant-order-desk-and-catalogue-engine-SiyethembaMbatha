package com.paynestsystem.rules;

/**
 * The role a rule plays when the engine runs it.
 */
public enum RuleKind {
    /** Must match for routing to continue. If it does not, no provider is chosen and fallback is not tried. */
    GATE,
    /** Nominates provider(s) when it matches. The best qualified nominee becomes the primary choice. */
    ROUTE,
    /** Consulted only when no ROUTE rule produced a provider that is available and serves the bank. */
    FALLBACK
}
