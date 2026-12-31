package com.example.logistics.accountant;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Sender xem hóa đơn, gửi chứng từ, theo dõi COD và bồi thường. Cần PostgreSQL dùng xong bỏ, đã có seed. */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ACC3_TEST_DB_URL", matches = ".+")
class SenderFinanceIntegrationTest {
    private static final RequestPostProcessor ACC = user("accountant@kargo.vn").roles("ACCOUNTANT");
    @TempDir static Path uploads;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url", () -> System.getenv("ACC3_TEST_DB_URL"));
        p.add("spring.datasource.username", () -> System.getenv().getOrDefault("ACC3_TEST_DB_USER", "postgres"));
        p.add("spring.datasource.password", () -> System.getenv().getOrDefault("ACC3_TEST_DB_PASSWORD", "postgres"));
        p.add("app.upload-dir", () -> uploads.toString());
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    private Long customer, contract, account, accountant, bank;
    private RequestPostProcessor me, other;

    @BeforeEach
    void setUp() {
        accountant = one("select id from user_account where email = 'accountant@kargo.vn'");
        customer = copy("customer", "select id from customer where code = 'CUST-002'", "'code', 'T' || :id, 'tax_code', null, 'contract_id', null, 'bank_account_id', null");
        contract = copy("contract", "select id from contract where customer_id = 2 order by id limit 1",
                "'customer_id', " + customer + ", 'contract_no', 'HD-T' || :id, 'end_date', null, 'credit_limit', 1000000");
        bank = one("""
                insert into bank_account (id, customer_id, bank_name, account_number, account_holder)
                values (nextval('app_id_seq'), ?, 'ACB', '00998877', 'TEST') returning id""", customer);
        jdbc.update("update customer set contract_id = ?, bank_account_id = ? where id = ?", contract, bank, customer);
        account = copy("user_account", "select id from user_account where email = 'sender2@kargo.vn'",
                "'customer_id', " + customer + ", 'email', 'fin' || :id || '@test', 'phone', null");
        me = user("fin" + account + "@test").roles("SENDER");
        other = user("sender2@kargo.vn").roles("SENDER");
    }

    @Test
    void slipBecomesAPaymentOnlyAfterTheAccountantConfirms() throws Exception {
        Long invoice = invoice("300000");
        order("DELIVERED", 0); // xong nhưng chưa vào hóa đơn: vẫn tính vào hạn mức
        BigDecimal unbilled = jdbc.queryForObject(
                "select total_fee from shipment_order where customer_id = ? and id not in (select order_id from invoice_line)",
                BigDecimal.class, customer);
        String left = String.format(java.util.Locale.US, "%,.0f ₫", new BigDecimal("700000").subtract(unbilled));
        page("/sender/invoices", me).andExpect(content().string(allOf(containsString("INV-T" + invoice),
                containsString("300,000 ₫"), containsString(left), containsString("Overdue"))));
        page("/sender/invoices/" + invoice, me).andExpect(content().string(containsString("Send slip")));
        page("/sender/invoices", other).andExpect(content().string(not(containsString("INV-T" + invoice))));
        for (String url : new String[]{"/sender/invoices/" + invoice, "/sender/invoices/" + invoice + "/proofs/1/document"}) {
            mvc.perform(get(url).with(other)).andExpect(status().isNotFound());
        }
        slip(invoice, "100000", other).andExpect(status().isNotFound());

        long before = files();
        slip(invoice, "300001", me).andExpect(flash().attribute("error", containsString("more than what is left")));
        slip(invoice, "0", me).andExpect(flash().attributeExists("error"));
        assertThat(files()).isEqualTo(before); // gửi hỏng thì không để lại tệp
        slip(invoice, "100000", me).andExpect(flash().attributeExists("ok"));
        slip(invoice, "50000", me).andExpect(flash().attribute("error", containsString("still checking")));
        assertThat(paid(invoice)).isEqualByComparingTo("0");
        page("/sender/invoices", me).andExpect(content().string(containsString("Payment slip being checked")));

        Long proof = one("select id from payment_proof where invoice_id = ?", invoice);
        page("/sender/invoices/" + invoice + "/proofs/" + proof + "/document", me);
        page("/receivables/payment-proofs", ACC).andExpect(content().string(containsString("INV-T" + invoice)));
        page("/receivables/payment-proofs/" + proof + "/document", ACC);
        String approve = "/receivables/payment-proofs/" + proof + "/approve";
        mvc.perform(post(approve).with(me).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(approve).param("amount", "100000").param("transactionDate", java.time.LocalDate.now().toString())
                .param("bankReference", "BANK-" + proof).param("version", "0").with(ACC).with(csrf())).andExpect(flash().attributeExists("ok"));
        mvc.perform(post(approve).param("amount", "100000").param("transactionDate", java.time.LocalDate.now().toString())
                .param("bankReference", "BANK-" + proof).param("version", "0").with(ACC).with(csrf())).andExpect(flash().attribute("error", containsString("already reviewed")));
        assertThat(paid(invoice)).isEqualByComparingTo("100000");
        page("/sender/invoices/" + invoice, me).andExpect(content().string(allOf(containsString("200,000 ₫"),
                containsString("Confirmed"), containsString("Bank transfer"))));

        slip(invoice, "200000", me).andExpect(flash().attributeExists("ok"));
        proof = one("select id from payment_proof where invoice_id = ? and status = 'PENDING'", invoice);
        // hóa đơn được trả bớt trong lúc chờ: không được ghi quá số còn nợ, chứng từ vẫn chờ
        jdbc.update("update invoice set paid_amount = 250000 where id = ?", invoice);
        mvc.perform(post("/receivables/payment-proofs/" + proof + "/approve").param("amount", "200000")
                .param("transactionDate", java.time.LocalDate.now().toString()).param("bankReference", "BANK-" + proof)
                .param("version", "0").with(ACC).with(csrf()))
                .andExpect(flash().attribute("error", containsString("exceeds")));
        assertThat(paid(invoice)).isEqualByComparingTo("250000");
        mvc.perform(post("/receivables/payment-proofs/" + proof + "/reject").param("reason", "Wrong amount").with(ACC).with(csrf()))
                .andExpect(flash().attributeExists("ok"));
        page("/sender/invoices/" + invoice, me).andExpect(content().string(allOf(containsString("Wrong amount"), containsString("Send slip"))));
        page("/receivables/payment-proofs?status=REJECTED", ACC).andExpect(content().string(containsString("INV-T" + invoice)));
    }

    @Test
    void codIsTrackedFromTheCourierToTheBankAccount() throws Exception {
        page("/sender/cod", me).andExpect(content().string(allOf(containsString("No statements yet"), containsString("•••• 8877"),
                containsString("No transactions match"))));
        page("/sender/cash-flow", me).andExpect(content().string(containsString("No orders match")));
        page("/sender/invoices", me).andExpect(content().string(containsString("You have no invoices yet")));

        Long courier = order("DELIVERED", 110000), received = order("DELIVERED", 120000), held = order("DELIVERED", 130000),
                draft = order("DELIVERED", 140000), closed = order("DELIVERED", 150000), paid = order("DELIVERED", 160000);
        order("IN_TRANSIT", 170000);
        jdbc.update("update shipment_order set held_from_recon = true where id = ?", held);
        for (Long id : new Long[]{received, held, draft, closed, paid}) collected(id);
        Long draftStatement = statement("DRAFT", draft), closedStatement = statement("CLOSED", closed), paidStatement = statement("PAID", paid);

        page("/sender/cod", me).andExpect(content().string(allOf(containsString("130,000 ₫</dd>"), // số dư: kỳ đã chốt, trừ cước 20.000
                containsString("110,000 ₫"), containsString("260,000 ₫"), // 120 + 140: bảng kê nháp chưa tính
                containsString("310,000 ₫"), containsString("-40,000 ₫"), containsString("-140,000 ₫"), containsString("Transfer to your bank account"),
                containsString("Ref. FT" + paidStatement), not(containsString("statements/" + draftStatement)), not(containsString("170,000")))));
        page("/sender/cod?kind=PAYOUT", me).andExpect(content().string(allOf(containsString("Transfer to your bank account"), not(containsString("+160,000 ₫")))));
        page("/sender/cod?q=" + waybill(paid).toLowerCase(), me).andExpect(content().string(allOf(containsString("+160,000 ₫"), not(containsString("+150,000 ₫")))));
        page("/sender/cod?from=2026-02-01&to=2026-01-01", me).andExpect(content().string(containsString("start date must be before")));
        String days = "?from=" + LocalDate.now().minusDays(3) + "&to=" + LocalDate.now().plusDays(1);
        assertThat(sheet("/sender/cod/export" + days, me)).isEqualTo(5); // 2 COD, 2 cước, 1 chuyển khoản
        assertThat(sheet("/sender/cod/export" + days + "&kind=FEE", me)).isEqualTo(2);
        assertThat(sheet("/sender/cod/export" + days, other)).isZero();

        page("/sender/cod/statements/" + paidStatement, me).andExpect(content().string(allOf(containsString(waybill(paid)),
                containsString("COD collected"), containsString("-20,000 ₫"), containsString("Money transferred"), containsString("ending 8877"))));
        page("/sender/cod/statements/" + closedStatement, me).andExpect(content().string(containsString("Awaiting transfer")));
        mvc.perform(get("/sender/cod/statements/" + draftStatement).with(me)).andExpect(status().isNotFound());
        mvc.perform(get("/sender/cod/statements/" + paidStatement).with(other)).andExpect(status().isNotFound());
        page("/sender/cod", other).andExpect(content().string(not(containsString(waybill(paid)))));
        page("/sender/cash-flow?waybill=" + waybill(paid), other).andExpect(content().string(containsString("No orders match")));
    }

    @Test
    void adjustmentWithoutAnOrderIsShownSoTheLinesAddUp() throws Exception {
        Long order = order("DELIVERED", 150000);
        collected(order);
        Long id = statement("CLOSED", order);
        jdbc.update("insert into statement_line (id, statement_id, line_type, amount, note) values (nextval('app_id_seq'), ?, 'ADJUSTMENT', 10000, 'Late pickup credit')", id);
        jdbc.update("update reconciliation_statement set net_payable = net_payable + 10000 where id = ?", id);

        page("/sender/cod/statements/" + id, me).andExpect(content().string(allOf(containsString("Late pickup credit"),
                containsString("<dt>Adjustments</dt><dd>10,000 ₫"), containsString("140,000 ₫"), containsString(waybill(order)))));
        page("/sender/cod?kind=ADJUSTMENT", me).andExpect(content().string(allOf(containsString("+10,000 ₫"), not(containsString("Delivery fee")))));
        page("/sender/cod?kind=FEE", me).andExpect(content().string(allOf(containsString("Delivery fee"), containsString("-20,000 ₫"))));
    }

    @Test
    void codIsNotTransferredOnHoldAndGoesToTheAccountOfThePeriod() throws Exception {
        jdbc.update("update bank_account set is_default = true where id = ?", bank);
        Long order = order("DELIVERED", 150000);
        collected(order);
        Long id = statement("CLOSED", order);
        bankRequest("VCB", "5554443210", me).andExpect(flash().attributeExists("ok"));
        transfer(id).andExpect(flash().attribute("transferError", containsString("on hold")));
        assertThat(jdbc.queryForObject("select status from reconciliation_statement where id = ?", String.class, id)).isEqualTo("CLOSED");

        String review = "/bank-verifications/" + one("select max(id) from change_request where customer_id = ?", customer);
        mvc.perform(post(review + "/approve").with(ACC).with(csrf())).andExpect(flash().attributeExists("ok"));
        transfer(id).andExpect(flash().attribute("message", "Transfer recorded."));
        assertThat(one("select bank_account_id from reconciliation_statement where id = ? and status = 'PAID'", id)).isEqualTo(bank);
    }

    @Test
    void headerLinksOnlyToPagesThatExist() throws Exception {
        page("/sender", me).andExpect(content().string(allOf(containsString("href=\"/password/change\""),
                not(containsString("href=\"/account")), not(containsString("href=\"/notifications")))));
        page("/password/change", me);
    }

    @Test
    void cashFlowReportFiltersAndAddsUpFinishedOrdersOnly() throws Exception {
        Long delivered = order("DELIVERED", 500000), returned = order("RETURNED", 400000), moving = order("IN_TRANSIT", 300000),
                free = order("DELIVERED", 200000);
        order("PENDING", 100000);
        jdbc.update("update shipment_order set shipping_fee = 30000, surcharge_total = 5000, discount_amount = 1000, total_fee = 34000 where customer_id = ?", customer);
        jdbc.update("update shipment_order set fee_settlement = 'RECEIVER_PAY' where id = ?", free);
        jdbc.update("update shipment_order set service_type = 'EXPRESS', pickup_date = '2026-03-05' where id = ?", returned);
        jdbc.update("""
                insert into order_status_history (id, order_id, actor_id, to_status, changed_at)
                values (nextval('app_id_seq'), ?, ?, 'DELIVERED', '2026-03-09 23:30:00+07')""", delivered, account);

        // 700.000 COD, cước 2 đơn mình trả: 68.000; đơn đang đi và đơn chưa xác nhận không cộng
        page("/sender/cash-flow", me).andExpect(content().string(allOf(containsString("700,000 ₫"), containsString("68,000 ₫"), containsString("632,000 ₫"),
                containsString("-34,000 ₫"), containsString("Paid by recipient"), containsString(waybill(moving)))));
        byte[] report = page("/sender/export?from=" + LocalDate.now().minusDays(300) + "&to=" + LocalDate.now(), me)
                .andReturn().getResponse().getContentAsByteArray();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(report))) {
            assertThat(wb.getSheet("Summary").getRow(2).getCell(1).getNumericCellValue()).isEqualTo(5);
            assertThat(wb.getSheet("Orders").getLastRowNum()).isEqualTo(5);
        }
        for (String[] f : new String[][]{{"service=EXPRESS&pickupFrom=2026-03-05&pickupTo=2026-03-05", "1"}, {"orderStatus=DELIVERED", "2"},
                {"stage=WITH_COURIER", "2"}, {"doneFrom=2026-03-09", "1"}, {"doneTo=2026-03-08", "0"}, {"waybill=" + waybill(moving), "1"},
                {"", "4"}, {"waybill=%25&service=&orderStatus=&stage=&pickupFrom=&pickupTo=&doneFrom=&doneTo=", "0"}}) {
            assertThat(sheet("/sender/cash-flow/export?" + f[0], me)).as(f[0]).isEqualTo(Integer.parseInt(f[1]));
        }
    }

    @Test
    void newBankAccountIsListedAsWaitingAndUsedOnlyAfterApproval() throws Exception {
        jdbc.update("update bank_account set is_default = true where id = ?", bank);
        page("/sender/bank-accounts", me).andExpect(content().string(allOf(containsString("•••• 8877"), containsString("Default"), containsString("id=\"bank-new\""))));
        bankRequest("VCB", "12", me).andExpect(flash().attribute("error", containsString("6-30 digits")));
        bankRequest("VCB", "5554443210", me).andExpect(flash().attributeExists("ok"));
        page("/sender/bank-accounts", me).andExpect(content().string(allOf(containsString("•••• 3210"), containsString("Being checked"),
                containsString("payouts are on hold"), not(containsString("id=\"bank-new\"")))));
        page("/sender/cod", me).andExpect(content().string(allOf(containsString("•••• 8877"), containsString("Payouts on hold"))));

        String review = "/bank-verifications/" + one("select max(id) from change_request where customer_id = ?", customer);
        mvc.perform(post(review + "/reject").param("note", "Blurry photo").with(ACC).with(csrf())).andExpect(flash().attributeExists("ok"));
        page("/sender/bank-accounts", me).andExpect(content().string(allOf(containsString("Blurry photo"), not(containsString("•••• 3210")))));
        bankRequest("VCB", "5554443210", me).andExpect(flash().attributeExists("ok"));
        review = "/bank-verifications/" + one("select max(id) from change_request where customer_id = ?", customer);
        mvc.perform(post(review + "/approve").with(ACC).with(csrf())).andExpect(flash().attributeExists("ok"));
        page("/sender/bank-accounts", me).andExpect(content().string(allOf(containsString("•••• 3210"), containsString("Not in use"),
                containsString("Use this account"), not(containsString("Blurry photo")))));
        page("/sender/cod", me).andExpect(content().string(allOf(containsString("•••• 3210"), containsString("Verified"))));
        mvc.perform(get("/sender/bank-accounts").with(ACC)).andExpect(status().isForbidden());
    }

    @Test
    void approvedCompensationIsFollowedUntilItIsCredited() throws Exception {
        Long invoice = invoice("300000");
        Long statement = statement("PAID", order("DELIVERED", 160000));
        Long complaint = one("""
                insert into complaint (id, order_id, created_by, complaint_no, complaint_type, description, claim_amount, status)
                values (nextval('app_id_seq'), ?, ?, ?, 'LOST', 'x', 90000, 'RESOLVED') returning id""",
                order("DELIVERED", 0), account, "CPT" + customer);
        jdbc.update("""
                insert into complaint_history (id, complaint_id, actor_id, complaint_action, note, created_at)
                values (nextval('app_id_seq'), ?, ?, 'RESOLVED', 'ok', now())""", complaint, accountant);
        Long comp = one("""
                insert into compensation (id, complaint_id, method, amount, status)
                values (nextval('app_id_seq'), ?, 'DISCOUNT', 80000, 'APPROVED') returning id""", complaint);
        String url = "/complaints/CPT" + customer;
        page("/complaints", me).andExpect(content().string(allOf(containsString("80,000 ₫"), containsString("Being processed"))));
        page(url, me).andExpect(content().string(containsString("You do not need to do anything")));

        mvc.perform(post("/receivables/compensations/" + comp + "/book").param("invoiceId", invoice.toString())
                .param("reason", "Lost parcel").with(ACC).with(csrf())).andExpect(flash().attributeExists("ok"));
        page("/complaints", me).andExpect(content().string(containsString("Credited")));
        page(url, me).andExpect(content().string(containsString("/sender/invoices/" + invoice)));
        page("/sender/invoices/" + invoice, me).andExpect(content().string(allOf(containsString("Lost parcel"), containsString("-80,000 ₫"), containsString("220,000 ₫"))));

        jdbc.update("update compensation set invoice_id = null, statement_id = ? where id = ?", statement, comp);
        page(url, me).andExpect(content().string(allOf(containsString("/sender/cod/statements/" + statement), containsString("already transferred"))));
        page("/admin/complaints/CPT" + customer, user("admin@kargo.vn").roles("ADMIN"))
                .andExpect(content().string(not(containsString("/sender/")))); // Admin không mở được trang của Sender
    }

    private ResultActions page(String url, RequestPostProcessor as) throws Exception {
        return mvc.perform(get(url).with(as)).andExpect(status().isOk());
    }

    private ResultActions slip(Long invoice, String amount, RequestPostProcessor as) throws Exception {
        return mvc.perform(multipart("/sender/invoices/" + invoice + "/proofs")
                .file(new MockMultipartFile("file", "slip.pdf", "application/pdf", "%PDF-1".getBytes()))
                .param("amount", amount).param("paidOn", LocalDate.now().toString()).param("referenceNo", "FT1").with(as).with(csrf()));
    }

    private ResultActions bankRequest(String name, String number, RequestPostProcessor as) throws Exception {
        return mvc.perform(multipart("/sender/bank-accounts").file(new MockMultipartFile("file", "bank.pdf", "application/pdf", "%PDF-1".getBytes()))
                .param("bankName", name).param("accountNumber", number).param("accountHolder", "TEST").with(as).with(csrf()));
    }

    /** Số dòng dữ liệu trong file Excel tải về. */
    private int sheet(String url, RequestPostProcessor as) throws Exception {
        byte[] file = page(url, as).andReturn().getResponse().getContentAsByteArray();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            return wb.getSheetAt(0).getLastRowNum();
        }
    }

    private static long files() throws Exception {
        try (var list = Files.list(uploads)) {
            return list.count();
        }
    }

    private Long invoice(String total) {
        Long id = one("""
                insert into invoice (id, customer_id, contract_id, issued_by, invoice_no, source_type, period_from, period_to,
                    issue_date, due_date, subtotal, discount_total, compensation_deduct, total_amount, paid_amount, status)
                select n, ?, ?, ?, 'INV-T' || n, 'ORDER', current_date - 60, current_date - 31, current_date - 30, current_date - 2,
                    t, 0, 0, t, 0, 'ISSUED' from (select nextval('app_id_seq') as n, ?::numeric as t) x returning id""",
                customer, contract, accountant, total);
        jdbc.update("""
                insert into invoice_line (id, invoice_id, order_id, fee_amount, surcharge_amount, discount_amount, line_total)
                values (nextval('app_id_seq'), ?, ?, ?::numeric, 0, 0, ?::numeric)""", id, order("DELIVERED", 0), total, total);
        return id;
    }

    private Long order(String status, int cod) {
        Long id = copy("shipment_order", "select min(order_id) from invoice_line", "'customer_id', " + customer + ", 'contract_id', " + contract
                + ", 'waybill_no', 'KGT' || :id, 'status', '" + status + "', 'cod_amount', " + cod + ", 'fee_settlement', 'SENDER_PAY'");
        copy("order_item", "select min(id) from order_item", "'order_id', " + id);
        return id;
    }

    private void collected(Long order) {
        Long remittance = one("""
                insert into cod_remittance (id, staff_id, received_by, remittance_no, business_date, expected_total, received_total, diff_amount, received_at)
                select n, (select min(id) from staff_profile), ?, 'RM' || n, current_date, 0, 0, 0, now()
                from (select nextval('app_id_seq') as n) x returning id""", accountant);
        jdbc.update("""
                insert into cod_collection (id, order_id, staff_id, remittance_id, expected_amount, collected_amount, diff_amount, status, collected_at)
                select nextval('app_id_seq'), id, (select min(id) from staff_profile), ?, cod_amount, cod_amount, 0, 'REMITTED', now()
                from shipment_order where id = ?""", remittance, order);
    }

    private ResultActions transfer(Long statement) throws Exception {
        return mvc.perform(post("/accountant/settlements/" + statement + "/transfer").param("transferRef", "FT1")
                .param("paidDate", LocalDate.now().toString()).with(ACC).with(csrf()));
    }

    private Long statement(String status, Long order) {
        boolean paid = status.equals("PAID");
        Long id = one("""
                insert into reconciliation_statement (id, customer_id, contract_id, bank_account_id, period_from, period_to, total_cod,
                    total_fee, net_payable, status, sent_at, closed_at, paid_at, transfer_ref)
                select n, ?, ?, ?, current_date - 14, current_date - 7, cod_amount, 20000, cod_amount - 20000, ?::statement_status, now(), now(),
                    case when ? then now() end, case when ? then 'FT' || n end
                from shipment_order o, (select nextval('app_id_seq') as n) x where o.id = ? returning id""",
                customer, contract, bank, status, paid, paid, order);
        jdbc.update("""
                insert into statement_line (id, statement_id, order_id, line_type, amount)
                select nextval('app_id_seq'), ?, id, t.k::statement_line_type, case t.k when 'COD' then cod_amount else -20000 end
                from shipment_order, (values ('COD'), ('DELIVERY_FEE')) t(k) where id = ?""", id, order);
        return id;
    }

    /** Sao một dòng seed sang id mới, thay vài cột. {@code :id} trong {@code changes} là id mới. */
    private Long copy(String table, String source, String changes) {
        Long id = one("select nextval('app_id_seq')");
        jdbc.update("insert into " + table + " select (jsonb_populate_record(r, jsonb_build_object('id', :id, ".replace(":id", id.toString())
                + changes.replace(":id", id.toString()) + "))).* from " + table + " r where id = (" + source + ")");
        return id;
    }

    private String waybill(Long order) {
        return jdbc.queryForObject("select waybill_no from shipment_order where id = ?", String.class, order);
    }

    private BigDecimal paid(Long invoice) {
        return jdbc.queryForObject("select paid_amount from invoice where id = ?", BigDecimal.class, invoice);
    }

    private Long one(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
