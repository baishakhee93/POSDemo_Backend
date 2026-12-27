package com.pos.config;

import com.pos.entity.*;
import com.pos.repository.*;
import com.pos.service.AccountPasswordService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@ConditionalOnProperty(name = "pos.seed-sample-data", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private final OrganizationRepository organizationRepository;
    private final StoreRepository storeRepository;
    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final TaxRateRepository taxRateRepository;
    private final HsnCodeRepository hsnCodeRepository;
    private final InvoiceTemplateRepository templateRepository;
    private final ExpenseCategoryRepository expenseCategoryRepository;
    private final LoyaltyProgramRepository loyaltyProgramRepository;
    private final SubscriptionPlanRepository planRepository;
    private final CashRegisterRepository registerRepository;

    @Autowired(required = false)
    private AccountPasswordService accountPasswordService;

    public DataSeeder(
            OrganizationRepository organizationRepository,
            StoreRepository storeRepository,
            PermissionRepository permissionRepository,
            RoleRepository roleRepository,
            UserAccountRepository userRepository,
            PasswordEncoder passwordEncoder,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository,
            ProductRepository productRepository,
            CustomerRepository customerRepository,
            TaxRateRepository taxRateRepository,
            HsnCodeRepository hsnCodeRepository,
            InvoiceTemplateRepository templateRepository,
            ExpenseCategoryRepository expenseCategoryRepository,
            LoyaltyProgramRepository loyaltyProgramRepository,
            SubscriptionPlanRepository planRepository,
            CashRegisterRepository registerRepository
    ) {
        this.organizationRepository = organizationRepository;
        this.storeRepository = storeRepository;
        this.permissionRepository = permissionRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.taxRateRepository = taxRateRepository;
        this.hsnCodeRepository = hsnCodeRepository;
        this.templateRepository = templateRepository;
        this.expenseCategoryRepository = expenseCategoryRepository;
        this.loyaltyProgramRepository = loyaltyProgramRepository;
        this.planRepository = planRepository;
        this.registerRepository = registerRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Store vendorStore = seedSecurityAndOrg();
        seedCatalogAndPosDefaults(vendorStore);
    }

    private Store seedSecurityAndOrg() {
        Organization org = organizationRepository.findByNameIgnoreCase("Default Retail Group").orElseGet(() -> {
            Organization o = new Organization();
            o.setName("Default Retail Group");
            o.setCurrencyCode("INR");
            o.setEmail("admin@pos.local");
            return organizationRepository.save(o);
        });

        Store store = storeRepository.findByCodeIgnoreCase("STR-001").orElseGet(() -> {
            Store s = new Store();
            s.setOrganization(org);
            s.setCode("STR-001");
            s.setName("Main Flagship Store");
            s.setStateCode("27");
            s.setStatus("ACTIVE");
            return storeRepository.save(s);
        });

        if (registerRepository.count() == 0) {
            CashRegister reg = new CashRegister();
            reg.setName("Front Counter Register 1");
            reg.setStoreId(store.getId());
            registerRepository.save(reg);
        }

        List<String> permCodes = List.of(
                "POS_SELL", "POS_VOID", "POS_REFUND",
                "CATALOG_READ", "CATALOG_WRITE",
                "INVENTORY_READ", "INVENTORY_WRITE",
                "REPORTS_READ", "USERS_MANAGE", "SETTINGS_MANAGE"
        );
        Set<Permission> allPerms = new HashSet<>();
        for (String code : permCodes) {
            Permission p = permissionRepository.findByCode(code).orElseGet(() -> {
                Permission np = new Permission();
                np.setCode(code);
                np.setName(code.replace('_', ' '));
                np.setModule(code.split("_")[0]);
                return permissionRepository.save(np);
            });
            allPerms.add(p);
        }

        Role adminRole = roleRepository.findByNameIgnoreCase("SUPER_ADMIN").orElseGet(() -> {
            Role r = new Role();
            r.setName("SUPER_ADMIN");
            r.setDescription("Full system access");
            r.setSystemRole(true);
            r.setPermissions(allPerms);
            return roleRepository.save(r);
        });

        Role cashierRole = roleRepository.findByNameIgnoreCase("CASHIER").orElseGet(() -> {
            Role cashier = new Role();
            cashier.setName("CASHIER");
            cashier.setDescription("Frontline POS sales and returns");
            cashier.setSystemRole(true);
            return roleRepository.save(cashier);
        });

        Role vendorRole = ensureRole("VENDOR", "Vendor store owner");
        Role customerRole = ensureRole("CUSTOMER", "Marketplace customer");

        if (userRepository.findByEmailIgnoreCaseAndDeletedFalse("admin@pos.local").isEmpty()) {
            UserAccount admin = new UserAccount();
            admin.setFullName("POS Administrator");
            admin.setEmail("admin@pos.local");
            applySeedPassword(admin, "Admin@123");
            admin.setPinHash(passwordEncoder.encode("1234"));
            admin.setOrganization(org);
            admin.setRoles(Set.of(adminRole));
            admin.setStores(Set.of(store));
            userRepository.save(admin);
        }

        if (userRepository.findByEmailIgnoreCaseAndDeletedFalse("cashier@pos.local").isEmpty()) {
            UserAccount cashier = new UserAccount();
            cashier.setFullName("Frontline Cashier");
            cashier.setEmail("cashier@pos.local");
            applySeedPassword(cashier, "Cashier@123");
            cashier.setPinHash(passwordEncoder.encode("5678"));
            cashier.setOrganization(org);
            cashier.setAccountStatus("APPROVED");
            cashier.setRoles(Set.of(cashierRole));
            cashier.setStores(Set.of(store));
            userRepository.save(cashier);
        }

        Store vendorStore = storeRepository.findByCodeIgnoreCase("VND-001").orElseGet(() -> {
            Store vs = new Store();
            vs.setOrganization(org);
            vs.setCode("VND-001");
            vs.setName("FreshMart Vendor Store");
            vs.setBusinessCategory("Grocery & Snacks");
            vs.setAddress("123 Market Street, Mumbai");
            vs.setStateCode("27");
            vs.setStatus("ACTIVE");
            return storeRepository.save(vs);
        });

        if (userRepository.findByEmailIgnoreCaseAndDeletedFalse("vendor@pos.local").isEmpty()) {
            UserAccount vendor = new UserAccount();
            vendor.setFullName("FreshMart Vendor");
            vendor.setEmail("vendor@pos.local");
            applySeedPassword(vendor, "Vendor@123");
            vendor.setOrganization(org);
            vendor.setAccountStatus("APPROVED");
            vendor.setRoles(Set.of(vendorRole));
            vendor.setStores(Set.of(vendorStore));
            userRepository.save(vendor);
        }

        if (userRepository.findByEmailIgnoreCaseAndDeletedFalse("customer@pos.local").isEmpty()) {
            UserAccount buyer = new UserAccount();
            buyer.setFullName("Marketplace Customer");
            buyer.setEmail("customer@pos.local");
            applySeedPassword(buyer, "Customer@123");
            buyer.setOrganization(org);
            buyer.setAccountStatus("APPROVED");
            buyer.setRoles(Set.of(customerRole));
            userRepository.save(buyer);
        }
        return vendorStore;
    }

    private void seedCatalogAndPosDefaults(Store vendorStore) {
        if (categoryRepository.count() == 0 && productRepository.count() == 0) {
            Category beverages = createCategory("Beverages", "Cold drinks, coffee, and tea");
            Category snacks = createCategory("Snacks", "Chips, biscuits, and packaged snacks");
            Category bakery = createCategory("Bakery", "Fresh bread and pastries");
            categoryRepository.saveAll(List.of(beverages, snacks, bakery));

            Brand houseBrand = new Brand();
            houseBrand.setName("House Select");
            brandRepository.save(houseBrand);

            productRepository.saveAll(List.of(
                    createProduct("Espresso", "BEV-001", "8901001000011", beverages, houseBrand, "3.50", "1.20", "5.00", 120, 15),
                    createProduct("Bottled Water 500ml", "BEV-002", "8901001000028", beverages, houseBrand, "1.50", "0.50", "0.00", 200, 25),
                    createProduct("Potato Chips 100g", "SNK-001", "8901002000018", snacks, houseBrand, "2.25", "1.00", "12.00", 80, 10),
                    createProduct("Croissant", "BAK-001", "8901003000015", bakery, houseBrand, "2.75", "1.10", "5.00", 40, 8)
            ));
        }

        if (vendorStore != null && productRepository.findBySkuIgnoreCase("VND-001").isEmpty()) {
            Category snacks = categoryRepository.findAll().stream()
                    .filter(c -> "Snacks".equalsIgnoreCase(c.getName()))
                    .findFirst().orElse(null);
            Brand houseBrand = brandRepository.findAll().stream().findFirst().orElse(null);
            Product vendorProduct = createProduct("Organic Trail Mix 250g", "VND-001", "8901004000012",
                    snacks, houseBrand, "199.00", "120.00", "5.00", 50, 5);
            vendorProduct.setStoreId(vendorStore.getId());
            vendorProduct.setDescription("Roasted nuts and dried berries from FreshMart Vendor Store");
            productRepository.save(vendorProduct);
        }

        if (customerRepository.count() == 0) {
            Customer walkIn = new Customer();
            walkIn.setName("Alex Morgan");
            walkIn.setPhone("+1-555-0101");
            walkIn.setEmail("alex.morgan@example.com");
            customerRepository.save(walkIn);
        }

        if (taxRateRepository.count() == 0) {
            TaxRate gst5 = new TaxRate();
            gst5.setName("GST 5%");
            gst5.setRatePercent(new BigDecimal("5.00"));
            gst5.setCgstPercent(new BigDecimal("2.50"));
            gst5.setSgstPercent(new BigDecimal("2.50"));
            gst5.setIgstPercent(new BigDecimal("5.00"));

            TaxRate gst18 = new TaxRate();
            gst18.setName("GST 18%");
            gst18.setRatePercent(new BigDecimal("18.00"));
            gst18.setCgstPercent(new BigDecimal("9.00"));
            gst18.setSgstPercent(new BigDecimal("9.00"));
            gst18.setIgstPercent(new BigDecimal("18.00"));
            taxRateRepository.saveAll(List.of(gst5, gst18));
        }

        if (hsnCodeRepository.count() == 0) {
            HsnCode hsn = new HsnCode();
            hsn.setCode("2106");
            hsn.setDescription("Food preparations not elsewhere specified");
            hsn.setDefaultGstPercent(new BigDecimal("18.00"));
            hsnCodeRepository.save(hsn);
        }

        if (templateRepository.count() == 0) {
            InvoiceTemplate tpl = new InvoiceTemplate();
            tpl.setName("Standard 80mm Thermal Receipt");
            tpl.setHeaderText("Thank you for shopping with us!");
            tpl.setFooterText("Returns accepted within 7 days with receipt.");
            tpl.setDefaultTemplate(true);
            templateRepository.save(tpl);
        }

        if (expenseCategoryRepository.count() == 0) {
            ExpenseCategory ec = new ExpenseCategory();
            ec.setName("Store Utilities");
            ec.setDescription("Electricity, internet, and water bills");
            expenseCategoryRepository.save(ec);
        }

        if (loyaltyProgramRepository.count() == 0) {
            LoyaltyProgram lp = new LoyaltyProgram();
            lp.setName("Retail Rewards");
            loyaltyProgramRepository.save(lp);
        }

        if (planRepository.count() == 0) {
            SubscriptionPlan starter = new SubscriptionPlan();
            starter.setName("Starter");
            starter.setMonthlyPrice(new BigDecimal("29.00"));
            starter.setMaxStores(1);
            starter.setMaxTerminals(3);

            SubscriptionPlan growth = new SubscriptionPlan();
            growth.setName("Multi-Store Growth");
            growth.setMonthlyPrice(new BigDecimal("99.00"));
            growth.setMaxStores(10);
            growth.setMaxTerminals(50);
            planRepository.saveAll(List.of(starter, growth));
        }
    }

    private void applySeedPassword(UserAccount user, String rawPassword) {
        if (accountPasswordService != null) {
            accountPasswordService.applyPassword(user, rawPassword, passwordEncoder);
        } else {
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
        }
    }

    private Role ensureRole(String name, String description) {
        return roleRepository.findByNameIgnoreCase(name).orElseGet(() -> {
            Role role = new Role();
            role.setName(name);
            role.setDescription(description);
            role.setSystemRole(true);
            return roleRepository.save(role);
        });
    }

    private Category createCategory(String name, String description) {
        Category c = new Category();
        c.setName(name);
        c.setDescription(description);
        return c;
    }

    private Product createProduct(
            String name, String sku, String barcode, Category category, Brand brand,
            String price, String costPrice, String taxRate, int stock, int lowThreshold
    ) {
        Product p = new Product();
        p.setName(name);
        p.setSku(sku);
        p.setBarcode(barcode);
        p.setCategory(category);
        p.setBrand(brand);
        p.setPrice(new BigDecimal(price));
        p.setCostPrice(new BigDecimal(costPrice));
        p.setTaxRatePercent(new BigDecimal(taxRate));
        p.setStockQuantity(stock);
        p.setLowStockThreshold(lowThreshold);
        p.setActive(true);
        return p;
    }
}
