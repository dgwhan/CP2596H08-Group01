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

import java.util.Optional;

/** Downloads documents associated with an invoice's receivables entries. */
@Controller
@RequestMapping("/receivables/invoices/{id}/documents")
@RequiredArgsConstructor
public class ArDocumentController {
    private final ArDocumentService documents;

    /** Downloads an adjustment document. */
    @GetMapping("/adjustments/{noteId}")
    public ResponseEntity<Resource> adjustment(@PathVariable Long id, @PathVariable Long noteId) {
        return response(documents.adjustment(id, noteId));
    }

    /** Downloads a payment document. */
    @GetMapping("/payments/{allocationId}")
    public ResponseEntity<Resource> payment(@PathVariable Long id, @PathVariable Long allocationId) {
        return response(documents.payment(id, allocationId));
    }

    private static ResponseEntity<Resource> response(Optional<Attachment> attachment) {
        if (attachment.isEmpty()) return ResponseEntity.notFound().build();
        Attachment file = attachment.get();
        return ResponseEntity.ok()
                .contentType(MediaTypeFactory.getMediaType(file.name()).orElse(MediaType.APPLICATION_OCTET_STREAM))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.name()).build().toString())
                .body(file.resource());
    }
}
