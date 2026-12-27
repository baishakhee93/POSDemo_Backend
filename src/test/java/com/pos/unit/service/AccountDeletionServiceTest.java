package com.pos.unit.service;

import com.pos.entity.*;
import com.pos.repository.*;
import com.pos.service.AccountDeletionService;
import com.pos.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountDeletionServiceTest {

    @Mock private AccountDeletionRequestRepository deletionRepository;
    @Mock private UserAccountRepository userRepository;
    @Mock private UserSessionRepository sessionRepository;
    @Mock private StoreRepository storeRepository;
    @Mock private ProductRepository productRepository;
    @Mock private AppNotificationRepository notificationRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private AccountDeletionService service;

    @Test
    void approvesVendorDeletionRequestAndSuspendsStoreAndProducts() {
        Role vendorRole = new Role();
        vendorRole.setName("VENDOR");

        Store store = new Store();
        store.setId(5L);
        store.setStatus("ACTIVE");

        UserAccount vendor = new UserAccount();
        vendor.setId(12L);
        vendor.setFullName("Vendor User");
        vendor.setEmail("v@pos.local");
        vendor.setRoles(Set.of(vendorRole));
        vendor.setStores(Set.of(store));

        AccountDeletionRequest req = new AccountDeletionRequest();
        req.setId(3L);
        req.setUser(vendor);
        req.setAccountType("VENDOR");
        req.setReason("Closing shop");
        req.setStatus("PENDING");

        Product product = new Product();
        product.setId(20L);
        product.setStoreId(5L);
        product.setActive(true);

        UserSession session = new UserSession();
        session.setUser(vendor);
        session.setRevoked(false);

        when(deletionRepository.findFirstByUserIdAndStatusIgnoreCaseOrderByCreatedAtDesc(12L, "PENDING"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(req));
        when(deletionRepository.save(any(AccountDeletionRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(deletionRepository.findById(3L)).thenReturn(Optional.of(req));
        when(userRepository.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sessionRepository.findAllByUserIdAndRevokedFalse(12L)).thenReturn(List.of(session));
        when(productRepository.findAllByStoreIdOrderByNameAsc(5L)).thenReturn(List.of(product));

        Map<String, Object> submitted = service.submitRequest(vendor, "Closing shop");
        assertThat(submitted).containsEntry("accountType", "VENDOR").containsEntry("status", "PENDING");

        Map<String, Object> approved = service.decide(3L, "APPROVED", "Verified closure");
        assertThat(approved).containsEntry("status", "APPROVED");
        assertThat(vendor.isDeleted()).isTrue();
        assertThat(vendor.isActive()).isFalse();
        assertThat(vendor.getAccountStatus()).isEqualTo("DELETED");
        assertThat(store.getStatus()).isEqualTo("SUSPENDED");
        assertThat(product.isDeleted()).isTrue();
        assertThat(product.isActive()).isFalse();
        assertThat(session.isRevoked()).isTrue();
        verify(auditLogService).record("ACCOUNT_DELETION_APPROVED", "USER", "12", null, "Verified closure");
    }

    @Test
    void rejectsDeletionRequestAndNotifiesCustomer() {
        Role customerRole = new Role();
        customerRole.setName("CUSTOMER");

        UserAccount customer = new UserAccount();
        customer.setId(15L);
        customer.setFullName("Customer User");
        customer.setEmail("c@pos.local");
        customer.setRoles(Set.of(customerRole));

        AccountDeletionRequest req = new AccountDeletionRequest();
        req.setId(4L);
        req.setUser(customer);
        req.setAccountType("CUSTOMER");
        req.setStatus("PENDING");

        when(deletionRepository.findById(4L)).thenReturn(Optional.of(req));
        when(deletionRepository.save(any(AccountDeletionRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, Object> rejected = service.decide(4L, "REJECTED", "Open order pending");
        assertThat(rejected).containsEntry("status", "REJECTED");
        assertThat(customer.isDeleted()).isFalse();
        verify(notificationRepository).save(any(AppNotification.class));
    }
}
