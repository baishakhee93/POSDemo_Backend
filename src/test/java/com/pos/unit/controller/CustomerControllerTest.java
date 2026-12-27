package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.dto.CustomerDtos.CustomerRequest;
import com.pos.dto.CustomerDtos.CustomerResponse;
import com.pos.entity.Customer;
import com.pos.entity.Invoice;
import com.pos.entity.PaymentMethod;
import com.pos.entity.PosOrder;
import com.pos.repository.CustomerRepository;
import com.pos.repository.InvoiceRepository;
import com.pos.repository.PosOrderRepository;
import com.pos.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerControllerTest {

    @Mock private CustomerService customerService;
    @Mock private CustomerRepository customerRepository;
    @Mock private PosOrderRepository orderRepository;
    @Mock private InvoiceRepository invoiceRepository;

    @InjectMocks
    private CustomerController controller;

    @Test
    void loyaltyOrdersInvoicesAndArchiveWork() {
        Customer c = new Customer();
        c.setId(1L);
        c.setName("Alex");
        c.setLoyaltyPoints(40);
        when(customerService.getCustomerEntity(1L)).thenReturn(c);

        PosOrder order = new PosOrder();
        order.setId(10L);
        order.setOrderNumber("POS-1");
        order.setTotalAmount(new BigDecimal("15.00"));
        order.setPaymentMethod(PaymentMethod.CASH);
        ReflectionTestUtils.setField(order, "createdAt", Instant.now());
        when(orderRepository.findAllByCustomerIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(order));
        when(invoiceRepository.findAllByCustomerIdOrderByIssuedAtDesc(1L)).thenReturn(List.of(new Invoice()));

        assertThat(controller.loyalty(1L)).containsEntry("loyaltyPoints", 40);
        assertThat(controller.customerOrders(1L)).hasSize(1);
        assertThat(controller.customerInvoices(1L)).hasSize(1);

        controller.archive(1L);
        assertThat(c.isArchived()).isTrue();
        verify(customerRepository).save(c);
    }
}
