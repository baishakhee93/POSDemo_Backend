package com.pos.service;

import java.math.BigDecimal;

public interface PayoutProvider {
    String providerCode();

    String transfer(Long storeId, BigDecimal amount, String idempotencyKey);
}
