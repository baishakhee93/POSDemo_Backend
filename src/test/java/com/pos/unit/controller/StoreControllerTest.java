package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.OrderStatus;
import com.pos.entity.PosOrder;
import com.pos.entity.Store;
import com.pos.repository.OrganizationRepository;
import com.pos.repository.PosOrderRepository;
import com.pos.repository.StoreRepository;
import com.pos.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StoreControllerTest {

    @Mock private StoreRepository storeRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private UserAccountRepository userRepository;
    @Mock private PosOrderRepository orderRepository;

    @InjectMocks
    private StoreController controller;

    @Test
    void createStoreAndComputeStoreSummary() {
        when(storeRepository.existsByCodeIgnoreCase("str-02")).thenReturn(false);
        when(storeRepository.save(any(Store.class))).thenAnswer(inv -> {
            Store s = inv.getArgument(0);
            s.setId(2L);
            ReflectionTestUtils.setField(s, "createdAt", Instant.now());
            return s;
        });

        var created = controller.create(new StoreController.StoreRequest(null, "str-02", "Branch 2", "Pune", "27", "GST", "111", "s@b.com"));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).containsEntry("code", "STR-02");

        Store store = new Store();
        store.setId(1L);
        store.setCode("STR-01");
        store.setName("Main");
        store.setStatus("ACTIVE");
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));

        PosOrder o = new PosOrder();
        o.setStoreId(1L);
        o.setStatus(OrderStatus.COMPLETED);
        o.setTotalAmount(new BigDecimal("100.00"));
        when(orderRepository.findAll()).thenReturn(List.of(o));
        when(userRepository.findAllByStoresIdAndDeletedFalse(1L)).thenReturn(List.of());

        var summary = controller.storeSummary(1L);
        assertThat(summary).containsEntry("completedOrderCount", 1);
        assertThat((BigDecimal) summary.get("totalRevenue")).isEqualByComparingTo("100.00");
    }
}
