package com.example.logistics.pricing.controller;

import com.example.logistics.common.util.Forms;
import com.example.logistics.entities.PriceRate;
import com.example.logistics.entities.PriceTable;
import com.example.logistics.entities.enums.CalcType;
import com.example.logistics.entities.enums.ServiceType;
import com.example.logistics.entities.enums.SurchargeCondition;
import com.example.logistics.pricing.dto.PriceImportResult;
import com.example.logistics.pricing.excel.PriceTemplateWriter;
import com.example.logistics.pricing.repository.PricingZoneRepository;
import com.example.logistics.pricing.service.PriceImportService;
import com.example.logistics.pricing.service.PriceRateService;
import com.example.logistics.pricing.service.PriceTableService;
import com.example.logistics.pricing.service.SurchargeService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
@RequestMapping("/price-table-list")
public class PriceTableController {

    private final PriceTableService tables;
    private final PriceRateService rates;
    private final PricingZoneRepository zones;
    private final PriceImportService importService;
    private final PriceTemplateWriter templateWriter;
    private final SurchargeService surchargeService;

    public PriceTableController(PriceTableService tables, PriceRateService rates, PricingZoneRepository zones,
                                PriceImportService importService, PriceTemplateWriter templateWriter,
                                SurchargeService surchargeService) {
        this.tables = tables;
        this.rates = rates;
        this.zones = zones;
        this.importService = importService;
        this.templateWriter = templateWriter;
        this.surchargeService = surchargeService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) Long edit, Model model) {
        model.addAttribute("tables", tables.listAll());
        if (edit != null) {
            PriceTable editing = tables.getById(edit);
            tables.requireDraft(editing);
            model.addAttribute("editing", editing);
        }
        return "accountant/pages/price-table-list";
    }

    @PostMapping
    public String save(@RequestParam(required = false) Long id,
                       @RequestParam(required = false) String code,
                       @RequestParam String name,
                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate effectiveFrom,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate effectiveTo,
                       @RequestParam Integer volumetricDivisor,
                       RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list", () -> {
            if (id == null) {
                tables.create(code, name, effectiveFrom, effectiveTo, volumetricDivisor);
            } else {
                tables.update(id, name, effectiveFrom, effectiveTo, volumetricDivisor);
            }
        });
    }

    @PostMapping("/{id}/activate")
    public String activate(@PathVariable Long id, RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list/" + id + "/publish-check", () -> tables.activate(id));
    }

    @GetMapping("/{id}/publish-check")
    public String publishCheck(@PathVariable Long id, Model model) {
        model.addAttribute("table", tables.getById(id));
        model.addAttribute("checks", tables.publishChecks(id));
        return "accountant/pages/price-table-publish-check";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list", () -> tables.delete(id));
    }

    @PostMapping("/{id}/duplicate")
    public String duplicate(@PathVariable Long id, RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list", () -> tables.duplicate(id));
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id,
                         @RequestParam(required = false) Long editRate,
                         @RequestParam(required = false) Long editSurcharge,
                         Model model) {
        PriceTable table = tables.getById(id);
        model.addAttribute("table", table);
        model.addAttribute("contractUseCount", tables.contractReferenceCount(id));
        model.addAttribute("contractReferences", tables.contractReferences(id));
        model.addAttribute("rates", rates.listByTable(id));
        model.addAttribute("zones", zones.findAllByOrderByCodeAsc());
        model.addAttribute("serviceTypes", ServiceType.values());
        if (editRate != null) {
            PriceRate editingRate = rates.getById(id, editRate);
            model.addAttribute("editingRate", editingRate);
        }
        model.addAttribute("surcharges", surchargeService.listByTable(id));
        model.addAttribute("calcTypes", CalcType.values());
        model.addAttribute("surchargeConditions", SurchargeCondition.values());
        if (editSurcharge != null) {
            model.addAttribute("editingSurcharge", surchargeService.getById(id, editSurcharge));
        }
        return "accountant/pages/price-rate-list";
    }

    @PostMapping("/{id}/rates")
    public String saveRate(@PathVariable Long id,
                           @RequestParam(required = false) Long rateId,
                           @RequestParam Long fromZoneId,
                           @RequestParam Long toZoneId,
                           @RequestParam ServiceType serviceType,
                           @RequestParam BigDecimal weightFromKg,
                           @RequestParam BigDecimal weightToKg,
                           @RequestParam BigDecimal basePrice,
                           @RequestParam(required = false) BigDecimal extraPricePerKg,
                           RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list/" + id, () -> {
            if (rateId == null) {
                rates.create(id, fromZoneId, toZoneId, serviceType, weightFromKg, weightToKg, basePrice, extraPricePerKg);
            } else {
                rates.update(id, rateId, fromZoneId, toZoneId, serviceType, weightFromKg, weightToKg, basePrice, extraPricePerKg);
            }
        });
    }

    @PostMapping("/{id}/rates/{rateId}/delete")
    public String deleteRate(@PathVariable Long id, @PathVariable Long rateId, RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list/" + id, () -> rates.delete(id, rateId));
    }

    @PostMapping("/{id}/rates/import")
    public String importRates(@PathVariable Long id, @RequestParam("file") MultipartFile file,
                              RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list/" + id, () -> {
            PriceImportResult result = importService.importRates(id, file);
            if (result.hasErrors()) {
                ra.addFlashAttribute("importErrors", result.errors());
                throw new IllegalArgumentException("File có " + result.errors().size() + " lỗi, chưa có dòng nào được lưu");
            }
        });
    }

    @GetMapping("/rates/import/template")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] bytes = templateWriter.write(zones.findAllByOrderByCodeAsc());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("price-rates-template.xlsx").build().toString())
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @PostMapping("/{id}/surcharges")
    public String saveSurcharge(@PathVariable Long id,
                                @RequestParam(required = false) Long surchargeId,
                                @RequestParam(required = false) String code,
                                @RequestParam String name,
                                @RequestParam CalcType calcType,
                                @RequestParam BigDecimal value,
                                @RequestParam(required = false) String conditionType,
                                RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list/" + id, () -> {
            if (surchargeId == null) {
                surchargeService.create(id, code, name, calcType, value, conditionType);
            } else {
                surchargeService.update(id, surchargeId, name, calcType, value, conditionType);
            }
        });
    }

    @PostMapping("/{id}/surcharges/{sid}/toggle")
    public String toggleSurcharge(@PathVariable Long id, @PathVariable Long sid, RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list/" + id, () -> surchargeService.toggleActive(id, sid));
    }

    @PostMapping("/{id}/surcharges/{sid}/delete")
    public String deleteSurcharge(@PathVariable Long id, @PathVariable Long sid, RedirectAttributes ra) {
        return Forms.submit(ra, "/price-table-list/" + id, () -> surchargeService.delete(id, sid));
    }
}
