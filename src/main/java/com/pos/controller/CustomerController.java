package com.pos.controller;

import com.pos.dto.CustomerDtos.CustomerRequest;
import com.pos.dto.CustomerDtos.CustomerResponse;
import com.pos.entity.Customer;
import com.pos.entity.Invoice;
import com.pos.entity.PosOrder;
import com.pos.repository.CustomerRepository;
import com.pos.repository.InvoiceRepository;
import com.pos.repository.PosOrderRepository;
import com.pos.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Customers", description = "Manage POS customers, search, history, and loyalty")
public class CustomerController {

    private final CustomerService customerService;
    private final CustomerRepository customerRepository;
    private final PosOrderRepository orderRepository;
    private final InvoiceRepository invoiceRepository;

    public CustomerController(
            CustomerService customerService,
            CustomerRepository customerRepository,
            PosOrderRepository orderRepository,
            InvoiceRepository invoiceRepository
    ) {
        this.customerService = customerService;
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.invoiceRepository = invoiceRepository;
    }

    @GetMapping
    @Operation(summary = "Customer list")
    public Page<CustomerResponse> list(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "name") Pageable pageable
    ) {
        return customerService.search(search, pageable);
    }

    @GetMapping("/search")
    @Operation(summary = "Search by name/mobile")
    public Page<CustomerResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "name") Pageable pageable
    ) {
        return customerService.search(q != null ? q : search, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Customer details")
    public CustomerResponse getById(@PathVariable Long id) {
        return customerService.findById(id);
    }

    @PostMapping
    @Operation(summary = "Register customer")
    public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(customerService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update customer")
    public CustomerResponse update(@PathVariable Long id, @Valid @RequestBody CustomerRequest request) {
        return customerService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Archive customer")
    public void archive(@PathVariable Long id) {
        Customer c = customerService.getCustomerEntity(id);
        c.setArchived(true);
        customerRepository.save(c);
    }

    @GetMapping("/{id}/orders")
    @Operation(summary = "Customer purchase history")
    public List<Map<String, Object>> customerOrders(@PathVariable Long id) {
        customerService.getCustomerEntity(id);
        return orderRepository.findAllByCustomerIdOrderByCreatedAtDesc(id).stream()
                .map(o -> Map.<String, Object>of(
                        "id", o.getId(),
                        "orderNumber", o.getOrderNumber(),
                        "status", o.getStatus(),
                        "totalAmount", o.getTotalAmount(),
                        "paymentMethod", o.getPaymentMethod(),
                        "createdAt", o.getCreatedAt()
                ))
                .toList();
    }

    @GetMapping("/{id}/loyalty")
    @Operation(summary = "Customer loyalty points")
    public Map<String, Object> loyalty(@PathVariable Long id) {
        Customer c = customerService.getCustomerEntity(id);
        return Map.of("customerId", c.getId(), "customerName", c.getName(), "loyaltyPoints", c.getLoyaltyPoints());
    }

    @GetMapping("/{id}/invoices")
    @Operation(summary = "Customer invoices")
    public List<Invoice> customerInvoices(@PathVariable Long id) {
        customerService.getCustomerEntity(id);
        return invoiceRepository.findAllByCustomerIdOrderByIssuedAtDesc(id);
    }
}
