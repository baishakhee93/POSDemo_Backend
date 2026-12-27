package com.pos.controller;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.pos.entity.Organization;
import com.pos.entity.Role;
import com.pos.entity.Store;
import com.pos.entity.UserAccount;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.repository.OrganizationRepository;
import com.pos.repository.RoleRepository;
import com.pos.repository.StoreRepository;
import com.pos.repository.UserAccountRepository;
import com.pos.service.AccountPasswordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Registration", description = "Public customer and vendor account applications")
public class RegistrationController {

    private final UserAccountRepository userRepository;
    private final RoleRepository roleRepository;
    private final OrganizationRepository organizationRepository;
    private final StoreRepository storeRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountPasswordService accountPasswordService;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class CustomerRegistrationRequest {
        @NotBlank
        private String fullName;
        @NotBlank
        @Email
        private String email;
        private String phone;
        @NotBlank
        private String password;
        private String imageUrl;

        public CustomerRegistrationRequest() {}

        public CustomerRegistrationRequest(String fullName, String email, String phone, String password, String imageUrl) {
            this.fullName = fullName;
            this.email = email;
            this.phone = phone;
            this.password = password;
            this.imageUrl = imageUrl;
        }

        public String fullName() { return fullName; }
        public String email() { return email; }
        public String phone() { return phone; }
        public String password() { return password; }
        public String imageUrl() { return imageUrl; }

        @JsonSetter("fullName")
        public void setFullName(String v) { if (hasText(v)) this.fullName = v; else if (this.fullName == null) this.fullName = v; }
        @JsonSetter("name")
        public void setNameAlias(String v) { if (!hasText(this.fullName)) this.fullName = v; }
        @JsonSetter("full_name")
        public void setFullNameSnakeAlias(String v) { if (!hasText(this.fullName)) this.fullName = v; }
        @JsonSetter("customerName")
        public void setCustomerNameAlias(String v) { if (!hasText(this.fullName)) this.fullName = v; }
        @JsonSetter("ownerName")
        public void setOwnerNameAlias(String v) { if (!hasText(this.fullName)) this.fullName = v; }

        @JsonSetter("email")
        public void setEmail(String v) { if (hasText(v)) this.email = v; else if (this.email == null) this.email = v; }
        @JsonSetter("username")
        public void setUsernameAlias(String v) { if (!hasText(this.email)) this.email = v; }
        @JsonSetter("userEmail")
        public void setUserEmailAlias(String v) { if (!hasText(this.email)) this.email = v; }

        @JsonSetter("phone")
        public void setPhone(String v) { if (hasText(v)) this.phone = v; }
        @JsonSetter("mobile")
        public void setMobileAlias(String v) { if (!hasText(this.phone)) this.phone = v; }
        @JsonSetter("mobileNumber")
        public void setMobileNumberAlias(String v) { if (!hasText(this.phone)) this.phone = v; }
        @JsonSetter("phoneNumber")
        public void setPhoneNumberAlias(String v) { if (!hasText(this.phone)) this.phone = v; }
        @JsonSetter("phone_number")
        public void setPhoneSnakeAlias(String v) { if (!hasText(this.phone)) this.phone = v; }

        @JsonSetter("password")
        public void setPassword(String v) { this.password = v; }

        @JsonSetter("imageUrl")
        public void setImageUrl(String v) { if (hasText(v)) this.imageUrl = v; }
        @JsonSetter("image")
        public void setImageAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("avatar")
        public void setAvatarAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("avatarUrl")
        public void setAvatarUrlAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("logoUrl")
        public void setLogoUrlAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("profileImage")
        public void setProfileImageAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("profileImageUrl")
        public void setProfileImageUrlAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("photoUrl")
        public void setPhotoUrlAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }

        private static boolean hasText(String s) { return s != null && !s.isBlank(); }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class VendorRegistrationRequest {
        private String ownerName;
        @NotBlank
        @Email
        private String email;
        private String phone;
        @NotBlank
        private String password;
        private String organizationName;
        @NotBlank
        private String storeName;
        private String address;
        private String businessCategory;
        private List<String> categories;
        private String estimatedStoreValue;
        private String imageUrl;
        private String cityAndState;
        private String city;
        private String state;
        private String stateCode;
        private String gstin;

        public VendorRegistrationRequest() {}

        public String ownerName() { return ownerName; }
        public String email() { return email; }
        public String phone() { return phone; }
        public String password() { return password; }
        public String organizationName() { return organizationName; }
        public String storeName() { return storeName; }
        public String address() { return address; }
        public String businessCategory() { return businessCategory; }
        public List<String> categories() { return categories; }
        public String estimatedStoreValue() { return estimatedStoreValue; }
        public String imageUrl() { return imageUrl; }
        public String cityAndState() { return cityAndState; }
        public String city() { return city; }
        public String state() { return state; }
        public String stateCode() { return stateCode; }
        public String gstin() { return gstin; }

        @JsonSetter("ownerName")
        public void setOwnerName(String v) { if (hasText(v)) this.ownerName = v; }
        @JsonSetter("fullName")
        public void setFullNameAlias(String v) { if (!hasText(this.ownerName)) this.ownerName = v; }
        @JsonSetter("name")
        public void setNameAlias(String v) { if (!hasText(this.ownerName)) this.ownerName = v; }
        @JsonSetter("owner")
        public void setOwnerAlias(String v) { if (!hasText(this.ownerName)) this.ownerName = v; }

        @JsonSetter("email")
        public void setEmail(String v) { this.email = v; }

        @JsonSetter("phone")
        public void setPhone(String v) { if (hasText(v)) this.phone = v; }
        @JsonSetter("mobile")
        public void setMobileAlias(String v) { if (!hasText(this.phone)) this.phone = v; }
        @JsonSetter("phoneNumber")
        public void setPhoneNumberAlias(String v) { if (!hasText(this.phone)) this.phone = v; }

        @JsonSetter("password")
        public void setPassword(String v) { this.password = v; }

        @JsonSetter("organizationName")
        public void setOrganizationName(String v) { this.organizationName = v; }

        @JsonSetter("storeName")
        public void setStoreName(String v) { if (hasText(v)) this.storeName = v; }
        @JsonSetter("businessName")
        public void setBusinessNameAlias(String v) { if (!hasText(this.storeName)) this.storeName = v; }
        @JsonSetter("shopName")
        public void setShopNameAlias(String v) { if (!hasText(this.storeName)) this.storeName = v; }

        @JsonSetter("address")
        public void setAddress(String v) { if (hasText(v)) this.address = v; }
        @JsonSetter("businessAddress")
        public void setBusinessAddressAlias(String v) { if (!hasText(this.address)) this.address = v; }
        @JsonSetter("addressLine1")
        public void setAddressLine1Alias(String v) { if (!hasText(this.address)) this.address = v; }
        @JsonSetter("streetAddress")
        public void setStreetAddressAlias(String v) { if (!hasText(this.address)) this.address = v; }

        @JsonSetter("businessCategory")
        public void setBusinessCategory(String v) { if (hasText(v)) this.businessCategory = v; }
        @JsonSetter("category")
        public void setCategoryAlias(String v) { if (!hasText(this.businessCategory)) this.businessCategory = v; }
        @JsonSetter("storeCategory")
        public void setStoreCategoryAlias(String v) { if (!hasText(this.businessCategory)) this.businessCategory = v; }
        @JsonSetter("vendorCategory")
        public void setVendorCategoryAlias(String v) { if (!hasText(this.businessCategory)) this.businessCategory = v; }
        @JsonSetter("businessType")
        public void setBusinessTypeAlias(String v) { if (!hasText(this.businessCategory)) this.businessCategory = v; }

        @JsonSetter("categories")
        public void setCategories(List<String> v) { if (v != null && !v.isEmpty()) this.categories = v; }
        @JsonSetter("businessCategories")
        public void setBusinessCategoriesAlias(List<String> v) { if (this.categories == null || this.categories.isEmpty()) this.categories = v; }
        @JsonSetter("categoryList")
        public void setCategoryListAlias(List<String> v) { if (this.categories == null || this.categories.isEmpty()) this.categories = v; }

        @JsonSetter("estimatedStoreValue")
        public void setEstimatedStoreValue(String v) { if (hasText(v)) this.estimatedStoreValue = v; }
        @JsonSetter("storeValue")
        public void setStoreValueAlias(String v) { if (!hasText(this.estimatedStoreValue)) this.estimatedStoreValue = v; }
        @JsonSetter("estimatedValue")
        public void setEstimatedValueAlias(String v) { if (!hasText(this.estimatedStoreValue)) this.estimatedStoreValue = v; }
        @JsonSetter("estStoreValue")
        public void setEstStoreValueAlias(String v) { if (!hasText(this.estimatedStoreValue)) this.estimatedStoreValue = v; }
        @JsonSetter("inventoryValue")
        public void setInventoryValueAlias(String v) { if (!hasText(this.estimatedStoreValue)) this.estimatedStoreValue = v; }

        @JsonSetter("imageUrl")
        public void setImageUrl(String v) { if (hasText(v)) this.imageUrl = v; }
        @JsonSetter("image")
        public void setImageAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("avatar")
        public void setAvatarAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("avatarUrl")
        public void setAvatarUrlAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("profileImage")
        public void setProfileImageAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("logoUrl")
        public void setLogoUrlAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("storeImage")
        public void setStoreImageAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }
        @JsonSetter("storeImageUrl")
        public void setStoreImageUrlAlias(String v) { if (!hasText(this.imageUrl)) this.imageUrl = v; }

        @JsonSetter("cityAndState")
        public void setCityAndState(String v) { if (hasText(v)) this.cityAndState = v; }
        @JsonSetter("location")
        public void setLocationAlias(String v) { if (!hasText(this.cityAndState)) this.cityAndState = v; }
        @JsonSetter("city")
        public void setCity(String v) { this.city = v; }
        @JsonSetter("state")
        public void setState(String v) { this.state = v; }
        @JsonSetter("stateCode")
        public void setStateCode(String v) { this.stateCode = v; }
        @JsonSetter("gstin")
        public void setGstin(String v) { this.gstin = v; }

        private static boolean hasText(String s) { return s != null && !s.isBlank(); }
    }

    public RegistrationController(
            UserAccountRepository userRepository,
            RoleRepository roleRepository,
            OrganizationRepository organizationRepository,
            StoreRepository storeRepository,
            PasswordEncoder passwordEncoder,
            AccountPasswordService accountPasswordService
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.organizationRepository = organizationRepository;
        this.storeRepository = storeRepository;
        this.passwordEncoder = passwordEncoder;
        this.accountPasswordService = accountPasswordService;
    }

    @PostMapping({"/users/register", "/customers/register", "/auth/register"})
    @Transactional
    @Operation(summary = "Register a customer account pending approval")
    public ResponseEntity<Map<String, Object>> registerCustomer(@Valid @RequestBody CustomerRegistrationRequest request) {
        UserAccount user = newUser(request.fullName(), request.email(), request.phone(), request.password(), "CUSTOMER");
        user.setImageUrl(firstNonBlank(request.imageUrl()));
        UserAccount saved = userRepository.save(user);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "userId", saved.getId(),
                "status", saved.getAccountStatus(),
                "message", "Registration submitted for approval"
        ));
    }

    @PostMapping("/vendors/register")
    @Transactional
    @Operation(summary = "Register a vendor and store pending approval")
    public ResponseEntity<Map<String, Object>> registerVendor(@Valid @RequestBody VendorRegistrationRequest request) {
        String storeName = request.storeName().trim();
        String ownerName = firstNonBlank(request.ownerName(), storeName);
        String orgName = firstNonBlank(request.organizationName(), storeName);
        String resolvedAddress = buildAddress(request);
        if (resolvedAddress == null) {
            throw new BadRequestException("Business address is required");
        }
        String resolvedState = firstNonBlank(request.stateCode(), request.state(), request.cityAndState(), request.city());

        String imageUrl = firstNonBlank(request.imageUrl());
        UserAccount user = newUser(ownerName, request.email(), request.phone(), request.password(), "VENDOR");
        user.setImageUrl(imageUrl);
        Organization organization = new Organization();
        organization.setName(orgName + " (" + UUID.randomUUID().toString().substring(0, 8) + ")");
        organization.setEmail(request.email().trim().toLowerCase());
        organization.setPhone(request.phone());
        organization.setAddress(resolvedAddress);
        Organization savedOrganization = organizationRepository.save(organization);
        user.setOrganization(savedOrganization);

        Store store = new Store();
        store.setOrganization(savedOrganization);
        store.setCode("VEN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        store.setName(storeName);
        store.setAddress(resolvedAddress);
        store.setStateCode(resolvedState);
        store.setGstin(request.gstin());
        store.setPhone(request.phone());
        store.setEmail(request.email().trim().toLowerCase());
        List<String> resolvedCategoryList = resolveCategories(request.businessCategory(), request.categories());
        String resolvedCategoryText = resolvedCategoryList.isEmpty() ? null : String.join(", ", resolvedCategoryList);

        store.setBusinessCategory(resolvedCategoryText);
        store.setEstimatedStoreValue(parseOptionalDecimal(request.estimatedStoreValue()));
        store.setImageUrl(imageUrl);
        store.setStatus("PENDING");
        Store savedStore = storeRepository.save(store);
        user.setStores(new java.util.HashSet<>(Set.of(savedStore)));
        UserAccount savedUser = userRepository.save(user);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", savedUser.getId());
        body.put("storeId", savedStore.getId());
        body.put("status", savedUser.getAccountStatus());
        body.put("category", resolvedCategoryText != null ? resolvedCategoryText : "");
        body.put("categories", resolvedCategoryList);
        body.put("message", "Vendor application submitted for approval");
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    private List<String> resolveCategories(String singleOrCsv, List<String> categories) {
        Set<String> unique = new LinkedHashSet<>();
        if (categories != null) {
            for (String item : categories) {
                addSplitCategories(unique, item);
            }
        }
        addSplitCategories(unique, singleOrCsv);
        return List.copyOf(unique);
    }

    private void addSplitCategories(Set<String> target, String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                target.add(trimmed);
            }
        }
    }

    private BigDecimal parseOptionalDecimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String cleaned = raw.trim().replace(",", "").replace("₹", "").replace("$", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(cleaned);
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                throw new BadRequestException("Estimated store value cannot be negative");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new BadRequestException("Invalid estimated store value: " + raw);
        }
    }

    private String firstNonBlank(String... values) {
        for (String val : values) {
            if (val != null && !val.isBlank()) {
                return val.trim();
            }
        }
        return null;
    }

    private String buildAddress(VendorRegistrationRequest request) {
        String base = firstNonBlank(request.address(), request.cityAndState());
        String cityState = firstNonBlank(request.cityAndState());
        if (base != null && cityState != null && !base.equalsIgnoreCase(cityState) && !base.contains(cityState)) {
            return base + ", " + cityState;
        }
        if (base != null) {
            return base;
        }
        String city = firstNonBlank(request.city());
        String state = firstNonBlank(request.state());
        if (city != null && state != null) return city + ", " + state;
        return firstNonBlank(city, state);
    }

    private UserAccount newUser(String name, String email, String phone, String password, String roleName) {
        String normalizedEmail = email.trim().toLowerCase();
        Optional<UserAccount> existingAccount = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existingAccount.isPresent()) {
            UserAccount existing = existingAccount.get();
            if (!existing.isDeleted()) {
                throw new ConflictException("An account already exists for this email");
            }
            existing.setEmail("deleted-" + existing.getId() + "-" + System.currentTimeMillis() + "-" + existing.getEmail());
            userRepository.saveAndFlush(existing);
        }
        Role role = resolveOrCreateRole(roleName);

        UserAccount user = new UserAccount();
        user.setFullName(name.trim());
        user.setEmail(normalizedEmail);
        user.setPhone(phone);
        accountPasswordService.applyPassword(user, password, passwordEncoder);
        user.setAccountStatus("PENDING");
        user.setActive(true);
        user.setRoles(new java.util.HashSet<>(Set.of(role)));
        return user;
    }

    private Role resolveOrCreateRole(String roleName) {
        return roleRepository.findByNameIgnoreCase(roleName).orElseGet(() -> {
            try {
                Role newRole = new Role();
                newRole.setName(roleName);
                newRole.setDescription(roleName + " self-registered account");
                newRole.setSystemRole(true);
                return roleRepository.saveAndFlush(newRole);
            } catch (DataIntegrityViolationException ex) {
                return roleRepository.findByNameIgnoreCase(roleName)
                        .orElseThrow(() -> ex);
            }
        });
    }
}
