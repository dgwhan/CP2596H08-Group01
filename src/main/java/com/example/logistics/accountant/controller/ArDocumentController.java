package com.example.logistics.accountant.controller;

import com.example.logistics.accountant.service.ArDocumentService;
import com.example.logistics.accountant.service.ArDocumentService.Attachment;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Optional;

/** Serves documents associated with an invoice's receivables entries. */
@Controller
@RequestMapping("/receivables/invoices/{id}/documents")
@RequiredArgsConstructor
public class ArDocumentController {
    private final ArDocumentService documents;

    /** Serves an adjustment document (inline preview or attachment download). */
    @GetMapping("/adjustments/{noteId}")
    public ResponseEntity<Resource> adjustment(@PathVariable Long id, @PathVariable Long noteId,
                                               @RequestParam(defaultValue = "false") boolean inline) {
        return response(documents.adjustment(id, noteId), inline);
    }

    /** Serves a payment document (inline preview or attachment download). */
    @GetMapping("/payments/{allocationId}")
    public ResponseEntity<Resource> payment(@PathVariable Long id, @PathVariable Long allocationId,
                                            @RequestParam(defaultValue = "false") boolean inline) {
        return response(documents.payment(id, allocationId), inline);
    }

    private static ResponseEntity<Resource> response(Optional<Attachment> attachment, boolean inline) {
        if (attachment.isEmpty()) return ResponseEntity.notFound().build();
        Attachment file = attachment.get();
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.name())
                .build();
        return ResponseEntity.ok()
                .contentType(MediaTypeFactory.getMediaType(file.name()).orElse(MediaType.APPLICATION_OCTET_STREAM))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(file.resource());
    }
}
