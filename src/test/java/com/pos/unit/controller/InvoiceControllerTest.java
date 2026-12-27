package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Invoice;
import com.pos.entity.PosOrder;
import com.pos.repository.CreditNoteRepository;
import com.pos.repository.InvoiceRepository;
import com.pos.repository.InvoiceTemplateRepository;
import com.pos.repository.PosOrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceControllerTest {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private CreditNoteRepository creditNoteRepository;
    @Mock private InvoiceTemplateRepository templateRepository;
    @Mock private PosOrderRepository orderRepository;

    @InjectMocks
    private InvoiceController controller;

    @Test
    void generateInvoiceAndDownloadPdfWork() {
        PosOrder order = new PosOrder();
        order.setId(1L);
        order.setTotalAmount(new BigDecimal("50.00"));
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = controller.generate(new InvoiceController.GenerateInvoiceRequest(1L));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody().getInvoiceNumber()).startsWith("INV-");

        Invoice inv = new Invoice();
        inv.setInvoiceNumber("INV-TEST");
        inv.setOrderId(1L);
        inv.setTotalAmount(new BigDecimal("50.00"));
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(inv));

        var pdf = controller.downloadPdf(1L);
        assertThat(pdf.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(new String(pdf.getBody())).contains("INV-TEST");
    }
}
