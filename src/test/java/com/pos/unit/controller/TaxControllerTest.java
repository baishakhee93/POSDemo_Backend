package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.repository.HsnCodeRepository;
import com.pos.repository.TaxGroupRepository;
import com.pos.repository.TaxRateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class TaxControllerTest {

    @Mock private TaxRateRepository taxRateRepository;
    @Mock private TaxGroupRepository taxGroupRepository;
    @Mock private HsnCodeRepository hsnCodeRepository;

    @InjectMocks
    private TaxController controller;

    @Test
    void calculateSupportsInclusiveCgstSgstAndExclusiveIgst() {
        var inclusiveIntra = controller.calculate(new TaxController.TaxCalcRequest(
                new BigDecimal("118.00"), new BigDecimal("18.00"), true, false
        ));
        assertThat((BigDecimal) inclusiveIntra.get("baseAmount")).isEqualByComparingTo("100.00");
        assertThat((BigDecimal) inclusiveIntra.get("cgstAmount")).isEqualByComparingTo("9.00");
        assertThat((BigDecimal) inclusiveIntra.get("sgstAmount")).isEqualByComparingTo("9.00");
        assertThat((BigDecimal) inclusiveIntra.get("igstAmount")).isEqualByComparingTo("0");

        var exclusiveInter = controller.calculate(new TaxController.TaxCalcRequest(
                new BigDecimal("100.00"), new BigDecimal("18.00"), false, true
        ));
        assertThat((BigDecimal) exclusiveInter.get("igstAmount")).isEqualByComparingTo("18.00");
        assertThat((BigDecimal) exclusiveInter.get("totalAmount")).isEqualByComparingTo("118.00");
    }
}
