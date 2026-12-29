package com.example.logistics.fleet.job;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentExpiryJobTest {

    @Mock JdbcTemplate jdbc;
    @Mock ObjectProvider<JavaMailSender> mailProvider;
    @Mock JavaMailSender mailSender;

    @Test
    @SuppressWarnings("unchecked")
    void notifyExpiringDocumentsGroupsEmailsByRecipient() {
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of(
                new String[]{"dispatcher@kargo.vn", "Vehicle 65C-12345: inspection expires on 2026-12-30"},
                new String[]{"dispatcher@kargo.vn", "Driver DRV-001: license expired on 2026-12-01"},
                new String[]{"admin@kargo.vn", "Vehicle 65C-12345: inspection expires on 2026-12-30"}
        ));
        when(mailProvider.getIfAvailable()).thenReturn(mailSender);

        DocumentExpiryJob job = new DocumentExpiryJob(jdbc, mailProvider);
        job.notifyExpiringDocuments();

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(captor.capture());

        List<SimpleMailMessage> sent = captor.getAllValues();
        assertThat(sent.get(0).getTo()).containsExactly("dispatcher@kargo.vn");
        assertThat(sent.get(0).getText()).contains("65C-12345", "DRV-001");
        assertThat(sent.get(1).getTo()).containsExactly("admin@kargo.vn");
    }

    @Test
    @SuppressWarnings("unchecked")
    void warningDaysFallsBackTo30WhenUnset() {
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of());
        DocumentExpiryJob job = new DocumentExpiryJob(jdbc, mailProvider);
        assertThat(job.warningDays()).isEqualTo(30);
    }
}
