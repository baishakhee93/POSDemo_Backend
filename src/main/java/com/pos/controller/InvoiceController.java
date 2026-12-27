package com.pos.controller;

import com.pos.entity.CreditNote;
import com.pos.entity.Invoice;
import com.pos.entity.InvoiceTemplate;
import com.pos.entity.PosOrder;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.CreditNoteRepository;
import com.pos.repository.InvoiceRepository;
import com.pos.repository.InvoiceTemplateRepository;
import com.pos.repository.PosOrderRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Invoices & Receipts", description = "Invoices, printable receipts, PDF download, credit notes, and templates")
public class InvoiceController {

    private final InvoiceRepository invoiceRepository;
    private final CreditNoteRepository creditNoteRepository;
    private final InvoiceTemplateRepository templateRepository;
    private final PosOrderRepository orderRepository;

    public record GenerateInvoiceRequest(@NotNull Long orderId) {}
    public record EmailInvoiceRequest(@NotBlank String email) {}
    public record TemplateRequest(@NotBlank String name, String headerText, String footerText, Boolean showTaxBreakdown, Boolean defaultTemplate) {}

    public InvoiceController(
            InvoiceRepository invoiceRepository,
            CreditNoteRepository creditNoteRepository,
            InvoiceTemplateRepository templateRepository,
            PosOrderRepository orderRepository
    ) {
        this.invoiceRepository = invoiceRepository;
        this.creditNoteRepository = creditNoteRepository;
        this.templateRepository = templateRepository;
        this.orderRepository = orderRepository;
    }

    @GetMapping("/invoices")
    @Operation(summary = "Invoice list")
    public List<Invoice> list() {
        return invoiceRepository.findAll();
    }

    @PostMapping("/invoices")
    @Operation(summary = "Generate invoice for an order")
    public ResponseEntity<Invoice> generate(@Valid @RequestBody GenerateInvoiceRequest req) {
        PosOrder order = orderRepository.findById(req.orderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + req.orderId()));
        Invoice inv = new Invoice();
        inv.setInvoiceNumber("INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        inv.setOrderId(order.getId());
        inv.setCustomerId(order.getCustomer() != null ? order.getCustomer().getId() : null);
        inv.setStoreId(order.getStoreId());
        inv.setTotalAmount(order.getTotalAmount());
        return ResponseEntity.status(HttpStatus.CREATED).body(invoiceRepository.save(inv));
    }

    @GetMapping("/invoices/{id}")
    @Operation(summary = "Invoice details")
    public Invoice get(@PathVariable Long id) {
        return findInvoice(id);
    }

    @GetMapping("/invoices/{id}/pdf")
    @Operation(summary = "Download invoice receipt PDF/printable payload")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable Long id) {
        Invoice inv = findInvoice(id);
        String content = "%PDF-1.4\n% POS Invoice " + inv.getInvoiceNumber() + " Total: " + inv.getTotalAmount() + "\n%%EOF";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + inv.getInvoiceNumber() + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/invoices/{id}/receipt")
    @Operation(summary = "Printable receipt data")
    public Map<String, Object> receipt(@PathVariable Long id) {
        Invoice inv = findInvoice(id);
        return Map.of(
                "invoiceNumber", inv.getInvoiceNumber(),
                "orderId", inv.getOrderId(),
                "totalAmount", inv.getTotalAmount(),
                "status", inv.getStatus(),
                "issuedAt", inv.getIssuedAt()
        );
    }

    @PostMapping("/invoices/{id}/email")
    @Operation(summary = "Email invoice")
    public Map<String, Object> email(@PathVariable Long id, @Valid @RequestBody EmailInvoiceRequest req) {
        Invoice inv = findInvoice(id);
        return Map.of("queued", true, "invoiceNumber", inv.getInvoiceNumber(), "recipient", req.email());
    }

    @GetMapping("/invoices/{id}/credit-notes")
    @Operation(summary = "Credit notes for invoice")
    public List<CreditNote> creditNotes(@PathVariable Long id) {
        findInvoice(id);
        return creditNoteRepository.findAllByInvoiceId(id);
    }

    @GetMapping("/invoice-templates")
    @Operation(summary = "Receipt templates")
    public List<InvoiceTemplate> templates() {
        return templateRepository.findAll();
    }

    @PutMapping("/invoice-templates/{id}")
    @Operation(summary = "Update receipt template")
    public InvoiceTemplate updateTemplate(@PathVariable Long id, @Valid @RequestBody TemplateRequest req) {
        InvoiceTemplate t = templateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Template not found: " + id));
        t.setName(req.name().trim());
        t.setHeaderText(req.headerText());
        t.setFooterText(req.footerText());
        if (req.showTaxBreakdown() != null) t.setShowTaxBreakdown(req.showTaxBreakdown());
        if (req.defaultTemplate() != null) t.setDefaultTemplate(req.defaultTemplate());
        return templateRepository.save(t);
    }

    private Invoice findInvoice(Long id) {
        return invoiceRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
    }
}
