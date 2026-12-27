package com.pos.service;

import com.pos.dto.CustomerDtos.CustomerRequest;
import com.pos.dto.CustomerDtos.CustomerResponse;
import com.pos.entity.Customer;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.CustomerRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public Page<CustomerResponse> search(String search, Pageable pageable) {
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        return customerRepository.searchCustomers(normalizedSearch, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public CustomerResponse findById(Long id) {
        return toResponse(getCustomerEntity(id));
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        String phone = normalizeOptional(request.phone());
        String email = normalizeOptional(request.email());

        if (phone != null && customerRepository.existsByPhone(phone)) {
            throw new ConflictException("Phone already registered: " + phone);
        }
        if (email != null && customerRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already registered: " + email);
        }

        Customer customer = new Customer();
        customer.setName(request.name().trim());
        customer.setPhone(phone);
        customer.setEmail(email);
        return toResponse(customerRepository.save(customer));
    }

    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request) {
        Customer customer = getCustomerEntity(id);
        String phone = normalizeOptional(request.phone());
        String email = normalizeOptional(request.email());

        if (phone != null && !phone.equals(customer.getPhone()) && customerRepository.existsByPhone(phone)) {
            throw new ConflictException("Phone already registered: " + phone);
        }
        if (email != null && !email.equalsIgnoreCase(customer.getEmail()) && customerRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already registered: " + email);
        }

        customer.setName(request.name().trim());
        customer.setPhone(phone);
        customer.setEmail(email);
        return toResponse(customerRepository.save(customer));
    }

    @Transactional
    public void delete(Long id) {
        Customer customer = getCustomerEntity(id);
        customerRepository.delete(customer);
    }

    public Customer getCustomerEntity(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));
    }

    private String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getEmail(),
                customer.getLoyaltyPoints(),
                customer.getCreatedAt()
        );
    }
}
