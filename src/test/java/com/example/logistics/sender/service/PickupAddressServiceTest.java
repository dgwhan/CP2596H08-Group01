package com.example.logistics.sender.service;

import com.example.logistics.entities.PickupAddress;
import com.example.logistics.entities.SenderAccount;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.location.WardCatalogRepository;
import com.example.logistics.sender.repository.PickupAddressRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PickupAddressServiceTest {
    private final PickupAddressRepository addresses = mock(PickupAddressRepository.class);
    private final WardCatalogRepository wards = mock(WardCatalogRepository.class);
    private final SenderService senders = mock(SenderService.class);
    private final PickupAddressService service = new PickupAddressService(addresses, wards, senders);

    @Test
    void addressOutsideServiceAreaIsSavedWithWarningButNeverDefault() {
        WardCatalog ward = new WardCatalog();
        ward.setId(4L);
        ward.setActive(true);
        SenderAccount sender = new SenderAccount();
        sender.setId(1L);
        PickupAddress a = new PickupAddress();
        a.setWard(ward);
        when(wards.findById(4L)).thenReturn(Optional.of(ward));
        when(senders.current("me@test")).thenReturn(sender);
        when(addresses.findByIdAndSenderAccountId(7L, 1L)).thenReturn(Optional.of(a));
        when(addresses.isServed(4L)).thenReturn(false);

        assertThat(service.save("me@test", null, 4L, "An", "0909000111", "1 Street")).isFalse();
        verify(addresses).save(any());
        assertThatThrownBy(() -> service.makeDefault("me@test", 7L)).hasMessageContaining("outside");

        a.setDefault(true);
        assertThatThrownBy(() -> service.save("me@test", 7L, 4L, "An", "0909000111", "1 Street"))
                .hasMessageContaining("inside the service area");
    }
}
