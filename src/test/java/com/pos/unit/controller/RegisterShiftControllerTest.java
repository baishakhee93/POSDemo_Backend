package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.CashMovement;
import com.pos.entity.CashRegister;
import com.pos.entity.CashierShift;
import com.pos.repository.CashMovementRepository;
import com.pos.repository.CashRegisterRepository;
import com.pos.repository.CashierShiftRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegisterShiftControllerTest {

    @Mock private CashRegisterRepository registerRepository;
    @Mock private CashierShiftRepository shiftRepository;
    @Mock private CashMovementRepository movementRepository;

    @InjectMocks
    private RegisterShiftController controller;

    @Test
    void openCashInCloseAndReconciliationWork() {
        when(registerRepository.findById(1L)).thenReturn(Optional.of(new CashRegister()));
        when(shiftRepository.save(any(CashierShift.class))).thenAnswer(inv -> {
            CashierShift s = inv.getArgument(0);
            if (s.getId() == null) ReflectionTestUtils.setField(s, "id", 1L);
            return s;
        });

        var opened = controller.openShift(new RegisterShiftController.OpenShiftRequest(
                1L, 1L, 1L, "Jane", new BigDecimal("500.00")
        ));
        assertThat(opened.getBody().getExpectedCash()).isEqualByComparingTo("500.00");

        CashierShift shift = opened.getBody();
        when(shiftRepository.findById(1L)).thenReturn(Optional.of(shift));
        when(movementRepository.save(any(CashMovement.class))).thenAnswer(inv -> inv.getArgument(0));

        controller.cashIn(1L, new RegisterShiftController.CashMoveRequest(new BigDecimal("100.00"), "Float"));
        controller.cashOut(1L, new RegisterShiftController.CashMoveRequest(new BigDecimal("50.00"), "Payout"));
        assertThat(shift.getExpectedCash()).isEqualByComparingTo("550.00");

        controller.closeShift(1L, new RegisterShiftController.CloseShiftRequest(new BigDecimal("545.00")));
        var recon = controller.reconciliation(1L);
        assertThat((BigDecimal) recon.get("variance")).isEqualByComparingTo("-5.00");
    }
}
