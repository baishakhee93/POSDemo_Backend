package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Subscription;
import com.pos.entity.SubscriptionInvoice;
import com.pos.entity.SubscriptionPlan;
import com.pos.repository.SubscriptionInvoiceRepository;
import com.pos.repository.SubscriptionPlanRepository;
import com.pos.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SubscriptionControllerTest {

    @Mock private SubscriptionPlanRepository planRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private SubscriptionInvoiceRepository invoiceRepository;

    @InjectMocks
    private SubscriptionController controller;

    @Test
    void subscribeAndUpgradeGenerateInvoices() {
        SubscriptionPlan starter = new SubscriptionPlan();
        ReflectionTestUtils.setField(starter, "id", 1L);
        starter.setName("Starter");
        starter.setMonthlyPrice(new BigDecimal("29.00"));

        SubscriptionPlan growth = new SubscriptionPlan();
        ReflectionTestUtils.setField(growth, "id", 2L);
        growth.setName("Growth");
        growth.setMonthlyPrice(new BigDecimal("99.00"));

        when(planRepository.findById(1L)).thenReturn(Optional.of(starter));
        when(planRepository.findById(2L)).thenReturn(Optional.of(growth));
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> {
            Subscription s = inv.getArgument(0);
            if (s.getId() == null) ReflectionTestUtils.setField(s, "id", 10L);
            return s;
        });

        var subRes = controller.subscribe(new SubscriptionController.CreateSubscriptionRequest(1L, 1L));
        assertThat(subRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        when(subscriptionRepository.findById(10L)).thenReturn(Optional.of(subRes.getBody()));
        Subscription upgraded = controller.upgrade(10L, new SubscriptionController.UpgradeRequest(2L));
        assertThat(upgraded.getPlan().getName()).isEqualTo("Growth");
        verify(invoiceRepository, times(2)).save(any(SubscriptionInvoice.class));
    }
}
