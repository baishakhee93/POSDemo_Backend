package com.pos.controller;

import com.pos.exception.ResourceNotFoundException;
import com.pos.service.PaymentProviderAdapter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@Tag(name = "Payment Webhooks", description = "Provider webhook extension point; adapters must verify provider signatures")
public class PaymentWebhookController {

    private final List<PaymentProviderAdapter> providerAdapters;

    public PaymentWebhookController(List<PaymentProviderAdapter> providerAdapters) {
        this.providerAdapters = providerAdapters;
    }

    @PostMapping("/api/v1/webhooks/payments/{provider}")
    @Operation(summary = "Receive a payment provider webhook")
    public Map<String, Object> webhook(
            @PathVariable String provider,
            @RequestBody Map<String, Object> payload
    ) {
        PaymentProviderAdapter adapter = providerAdapters.stream()
                .filter(candidate -> candidate.providerCode().equalsIgnoreCase(provider))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_IMPLEMENTED, "No payment adapter configured for provider " + provider));
        return adapter.processVerifiedWebhook(payload);
    }
}
