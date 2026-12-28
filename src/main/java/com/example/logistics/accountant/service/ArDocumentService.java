package com.example.logistics.accountant.service;

import com.example.logistics.accountant.exception.ArBillingException;
import com.example.logistics.accountant.repository.ArAdjustmentNoteRepository;
import com.example.logistics.accountant.repository.ArPaymentAllocationRepository;
import com.example.logistics.sender.service.DocumentStore;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.function.Function;

/** Stores and retrieves documents associated with receivables entries. */
@Service
@RequiredArgsConstructor
public class ArDocumentService {
    private final DocumentStore store;
    private final ArAdjustmentNoteRepository adjustments;
    private final ArPaymentAllocationRepository allocations;

    /**
     * Saves an optional document and records its name with the business operation.
     * Removes the uploaded file if the operation fails.
     */
    public <T> T withDocument(MultipartFile file, boolean required, Function<String, T> operation) {
        if (file == null || file.isEmpty()) {
            if (required) throw new ArBillingException("Attach a PDF, PNG or JPG document.");
            return operation.apply(null);
        }
        String name;
        try {
            name = store.save(file);
        } catch (IllegalArgumentException e) {
            throw new ArBillingException(e.getMessage());
        } catch (UncheckedIOException e) {
            throw new ArBillingException("Unable to store the document. Please try again.");
        }
        try {
            return operation.apply(name);
        } catch (RuntimeException e) {
            try {
                store.delete(name);
            } catch (UncheckedIOException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw e;
        }
    }

    public record Attachment(String name, Resource resource) {
    }

    /** Indicates whether a stored attachment can be offered for download. */
    public boolean isStored(String name) {
        return store.isStoredName(name);
    }

    /** Loads an adjustment document belonging to the given invoice. */
    @Transactional(readOnly = true)
    public Optional<Attachment> adjustment(Long invoiceId, Long noteId) {
        return adjustments.findById(noteId)
                .filter(note -> note.getInvoice().getId().equals(invoiceId))
                .flatMap(note -> attachment(note.getDocumentUrl()));
    }

    /** Loads a payment document belonging to an allocation on the given invoice. */
    @Transactional(readOnly = true)
    public Optional<Attachment> payment(Long invoiceId, Long allocationId) {
        return allocations.findById(allocationId)
                .filter(allocation -> allocation.getInvoice().getId().equals(invoiceId))
                .flatMap(allocation -> attachment(allocation.getPayment().getDocumentUrl()));
    }

    private Optional<Attachment> attachment(String name) {
        if (!store.isStoredName(name)) return Optional.empty();
        Resource resource = store.load(name);
        return resource.exists() ? Optional.of(new Attachment(name, resource)) : Optional.empty();
    }
}
