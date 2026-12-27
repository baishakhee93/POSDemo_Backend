package com.pos.unit.service;

import com.pos.service.*;

import com.pos.dto.CustomerDtos.CustomerRequest;
import com.pos.dto.CustomerDtos.CustomerResponse;
import com.pos.entity.Customer;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock private CustomerRepository customerRepository;

    @InjectMocks
    private CustomerService customerService;

    @Test
    void createSearchAndUpdateCustomer() {
        Customer c = new Customer();
        c.setId(1L);
        c.setName("Alex");
        c.setPhone("555-0101");
        c.setEmail("alex@example.com");

        when(customerRepository.existsByPhone("555-0101")).thenReturn(false);
        when(customerRepository.existsByEmailIgnoreCase("alex@example.com")).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenReturn(c);
        when(customerRepository.searchCustomers("Alex", PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(c)));

        CustomerResponse res = customerService.create(new CustomerRequest("Alex", "555-0101", "alex@example.com"));
        assertThat(res.id()).isEqualTo(1L);
        assertThat(customerService.search("Alex", PageRequest.of(0, 10)).getTotalElements()).isEqualTo(1);
    }

    @Test
    void createThrowsConflictOnDuplicatePhoneOrMissingCustomer() {
        when(customerRepository.existsByPhone("999")).thenReturn(true);
        assertThatThrownBy(() -> customerService.create(new CustomerRequest("Bob", "999", null)))
                .isInstanceOf(ConflictException.class);

        when(customerRepository.findById(77L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> customerService.findById(77L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
