package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Customer;
import com.pos.entity.LoyaltyTransaction;
import com.pos.exception.BadRequestException;
import com.pos.repository.CustomerRepository;
import com.pos.repository.LoyaltyProgramRepository;
import com.pos.repository.LoyaltyTransactionRepository;
import com.pos.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoyaltyControllerTest {

    @Mock private LoyaltyProgramRepository programRepository;
    @Mock private LoyaltyTransactionRepository txRepository;
    @Mock private CustomerService customerService;
    @Mock private CustomerRepository customerRepository;

    @InjectMocks
    private LoyaltyController controller;

    @Test
    void earnAndRedeemLoyaltyPointsAndRejectOverRedeem() {
        Customer c = new Customer();
        c.setId(1L);
        c.setName("Alex");
        c.setLoyaltyPoints(10);
        when(customerService.getCustomerEntity(1L)).thenReturn(c);

        var earnRes = controller.earn(new LoyaltyController.PointsRequest(1L, 15, "SALE-1"));
        assertThat(earnRes).containsEntry("newBalance", 25);

        var redeemRes = controller.redeem(new LoyaltyController.PointsRequest(1L, 5, "SALE-2"));
        assertThat(redeemRes).containsEntry("newBalance", 20);
        verify(txRepository, times(2)).save(any(LoyaltyTransaction.class));

        assertThatThrownBy(() -> controller.redeem(new LoyaltyController.PointsRequest(1L, 100, "SALE-3")))
                .isInstanceOf(BadRequestException.class);
    }
}
