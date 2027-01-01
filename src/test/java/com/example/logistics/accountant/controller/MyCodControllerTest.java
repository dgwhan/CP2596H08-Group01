package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.service.MyCodService;
import com.example.logistics.common.storage.DocumentStore;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.fleet.repository.DriverRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class MyCodControllerTest {
    private final MyCodService cod = mock(MyCodService.class);
    private final DriverRepository staff = mock(DriverRepository.class);
    private final MyCodController controller = new MyCodController(cod, staff, mock(DocumentStore.class));

    @Test
    void jumpUsesOneBasedPageNumbersAndKeepsPageSizeBounded() {
        StaffProfile profile = new StaffProfile();
        profile.setId(7L);
        when(staff.findByUserEmail("delivery")).thenReturn(Optional.of(profile));
        when(cod.list(7L, null, null, null, "", PageRequest.of(50, 20)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(50, 20), 1023));
        var model = new ExtendedModelMap();
        assertThat(controller.list(() -> "delivery", 0, 51, "", null, null, null, model)).isEqualTo("trip/my-cod");
        assertThat(((org.springframework.data.domain.Page<?>) model.get("rows")).getNumber()).isEqualTo(50);
        verify(cod).list(7L, null, null, null, "", PageRequest.of(50, 20));
    }

    @Test
    void outOfRangePageReturnsTheLastAvailablePage() {
        StaffProfile profile = new StaffProfile();
        profile.setId(7L);
        when(staff.findByUserEmail("delivery")).thenReturn(Optional.of(profile));
        when(cod.list(7L, null, null, null, "", PageRequest.of(99, 20)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(99, 20), 1023));
        when(cod.list(7L, null, null, null, "", PageRequest.of(51, 20)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(51, 20), 1023));
        var model = new ExtendedModelMap();
        controller.list(() -> "delivery", 99, null, "", null, null, null, model);
        assertThat(((org.springframework.data.domain.Page<?>) model.get("rows")).getNumber()).isEqualTo(51);
    }
}
