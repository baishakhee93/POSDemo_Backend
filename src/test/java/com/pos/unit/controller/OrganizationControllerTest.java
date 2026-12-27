package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Organization;
import com.pos.exception.ConflictException;
import com.pos.repository.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrganizationControllerTest {

    @Mock private OrganizationRepository organizationRepository;
    @InjectMocks private OrganizationController controller;

    @Test
    void createAndListOrganizations() {
        Organization org = new Organization();
        org.setId(1L);
        org.setName("Acme");
        when(organizationRepository.existsByNameIgnoreCase("Acme")).thenReturn(false);
        when(organizationRepository.save(any(Organization.class))).thenReturn(org);
        when(organizationRepository.findAll()).thenReturn(List.of(org));
        when(organizationRepository.findById(1L)).thenReturn(Optional.of(org));

        var created = controller.create(new OrganizationController.OrganizationRequest("Acme", "27AA", "a@b.com", "123", "NY", "usd"));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.list()).hasSize(1);
        assertThat(controller.getById(1L).getName()).isEqualTo("Acme");
    }

    @Test
    void createThrowsConflictWhenNameExists() {
        when(organizationRepository.existsByNameIgnoreCase("Acme")).thenReturn(true);
        assertThatThrownBy(() -> controller.create(new OrganizationController.OrganizationRequest("Acme", null, null, null, null, null)))
                .isInstanceOf(ConflictException.class);
    }
}
