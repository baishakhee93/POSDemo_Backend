package com.pos.service;

import com.pos.entity.PaymentMethod;
import java.math.BigDecimal;
import java.util.Map;

public interface PaymentProviderAdapter {
    record Initiation(String providerReference, Map<String, Object> clientParameters) {}

    String providerCode();

    Initiation initiate(Long paymentId, PaymentMethod method, BigDecimal amount);

    void refund(String providerReference, BigDecimal amount);

    Map<String, Object> processVerifiedWebhook(Map<String, Object> payload);
}
