package com.pos.unit.config;

import com.pos.config.*;

import com.pos.entity.Organization;
import com.pos.entity.Permission;
import com.pos.entity.Role;
import com.pos.entity.Store;
import com.pos.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DataSeederTest {

    @Mock private OrganizationRepository organizationRepository;
    @Mock private StoreRepository storeRepository;
    @Mock private PermissionRepository permissionRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserAccountRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BrandRepository brandRepository;
    @Mock private ProductRepository productRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private TaxRateRepository taxRateRepository;
    @Mock private HsnCodeRepository hsnCodeRepository;
    @Mock private InvoiceTemplateRepository templateRepository;
    @Mock private ExpenseCategoryRepository expenseCategoryRepository;
    @Mock private LoyaltyProgramRepository loyaltyProgramRepository;
    @Mock private SubscriptionPlanRepository planRepository;
    @Mock private CashRegisterRepository registerRepository;

    @InjectMocks
    private DataSeeder dataSeeder;

    @Test
    void runSeedsDefaultsWhenDatabaseIsEmpty() {
        when(organizationRepository.findByNameIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(organizationRepository.save(any(Organization.class))).thenAnswer(inv -> inv.getArgument(0));
        when(storeRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(storeRepository.save(any(Store.class))).thenAnswer(inv -> inv.getArgument(0));
        when(registerRepository.count()).thenReturn(0L);
        when(permissionRepository.findByCode(anyString())).thenReturn(Optional.empty());
        when(permissionRepository.save(any(Permission.class))).thenAnswer(inv -> inv.getArgument(0));
        when(roleRepository.findByNameIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse(anyString())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(categoryRepository.count()).thenReturn(0L);
        when(productRepository.count()).thenReturn(0L);
        when(customerRepository.count()).thenReturn(0L);
        when(taxRateRepository.count()).thenReturn(0L);
        when(hsnCodeRepository.count()).thenReturn(0L);
        when(templateRepository.count()).thenReturn(0L);
        when(expenseCategoryRepository.count()).thenReturn(0L);
        when(loyaltyProgramRepository.count()).thenReturn(0L);
        when(planRepository.count()).thenReturn(0L);

        dataSeeder.run();

        verify(organizationRepository).save(any(Organization.class));
        verify(storeRepository, times(2)).save(any(Store.class));
        verify(userRepository, times(4)).save(any());
        verify(categoryRepository).saveAll(anyList());
        verify(productRepository).saveAll(anyList());
        verify(productRepository).save(any(com.pos.entity.Product.class));
        verify(planRepository).saveAll(anyList());
    }

    @Test
    void runSkipsCatalogSeedingWhenAlreadyPresent() {
        Organization org = new Organization();
        Store store = new Store();
        store.setId(1L);
        when(organizationRepository.findByNameIgnoreCase(anyString())).thenReturn(Optional.of(org));
        when(storeRepository.findByCodeIgnoreCase(anyString())).thenReturn(Optional.of(store));
        when(registerRepository.count()).thenReturn(1L);
        when(permissionRepository.findByCode(anyString())).thenReturn(Optional.of(new Permission()));
        when(roleRepository.findByNameIgnoreCase(anyString())).thenReturn(Optional.of(new Role()));
        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse(anyString())).thenReturn(Optional.of(new com.pos.entity.UserAccount()));
        when(categoryRepository.count()).thenReturn(3L);
        when(productRepository.findBySkuIgnoreCase("VND-001")).thenReturn(Optional.of(new com.pos.entity.Product()));
        when(customerRepository.count()).thenReturn(1L);
        when(taxRateRepository.count()).thenReturn(2L);
        when(hsnCodeRepository.count()).thenReturn(1L);
        when(templateRepository.count()).thenReturn(1L);
        when(expenseCategoryRepository.count()).thenReturn(1L);
        when(loyaltyProgramRepository.count()).thenReturn(1L);
        when(planRepository.count()).thenReturn(2L);

        dataSeeder.run();

        verify(productRepository, never()).saveAll(anyList());
        verify(userRepository, never()).save(any());
    }
}
