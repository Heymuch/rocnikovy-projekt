package cz.feicargo.order.entity

/** Důvod, proč objednávku nebylo možné zařadit do vlaku (stav [OrderStatus.EXPIRED]). */
enum class OrderExpirationReason {
    /** Do preferovaného příjezdu už přepravu nelze stihnout. */
    ARRIVAL_NO_LONGER_ACHIEVABLE,

    /** Zásilka i s vagóny je těžší, než utáhne nejsilnější lokomotiva. */
    EXCEEDS_LOCOMOTIVE_CAPACITY,
}
