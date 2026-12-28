package com.example.logistics.order.service;

import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.GoodsType;
import com.example.logistics.entities.enums.ServiceType;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Nhãn dán kiện khổ A6, mỗi kiện một trang. Mã QR chứa đúng mã vận đơn để máy quét ở bưu cục đọc. */
@Component
public class OrderLabelWriter {
    // font có đủ dấu tiếng Việt, nằm sẵn trong jar của PDFBox
    private static final String FONT = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final PDRectangle PAGE = PDRectangle.A6;
    private static final float MARGIN = 14;
    private static final float WIDTH = PAGE.getWidth() - 2 * MARGIN;
    private static final float QR = 96;

    public byte[] write(ShipmentOrder o, OrderItem item) {
        try (PDDocument doc = new PDDocument(); InputStream ttf = PDDocument.class.getResourceAsStream(FONT);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType0Font font = PDType0Font.load(doc, ttf);
            BitMatrix qr = new QRCodeWriter().encode(o.getWaybillNo(), BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.MARGIN, 0));
            for (int n = 1; n <= o.getPackageCount(); n++) {
                PDPage page = new PDPage(PAGE);
                doc.addPage(page);
                try (PDPageContentStream c = new PDPageContentStream(doc, page)) {
                    draw(new Canvas(c, font), o, item, qr, n);
                }
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (WriterException e) {
            throw new IllegalStateException("Could not create the QR code.", e);
        }
    }

    // Chỉ dùng đen trắng để in được trên máy in nhiệt
    private static void draw(Canvas p, ShipmentOrder o, OrderItem item, BitMatrix qr, int n) throws IOException {
        float top = PAGE.getHeight() - MARGIN;
        p.y = top - 16;
        p.bold("KARGO", 20, WIDTH, 1);
        p.tag(o.getServiceType().name(), top, o.getServiceType() == ServiceType.EXPRESS);
        if (o.isFragile()) p.tag("FRAGILE", top, false);
        p.lineAt(top - 26);

        p.qr(qr, MARGIN, top - 34 - QR);
        p.x = MARGIN + QR + 12;
        float column = WIDTH - QR - 12;
        p.y = top - 48;
        p.bold(o.getWaybillNo(), 17, column, 1);
        p.y -= 2;
        p.text("Package " + n + " / " + o.getPackageCount(), 12, column, 1);
        p.text("Total weight " + o.getActualWeightKg().stripTrailingZeros().toPlainString() + " kg", 9, column, 1);
        p.text("Pickup " + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(o.getPickupDate()), 9, column, 1);
        p.x = MARGIN;

        p.lineAt(top - 42 - QR);
        p.y = top - 54 - QR;
        p.text("TO", 8, WIDTH, 1);
        p.y -= 5;
        p.bold(o.getRecipientName(), 15, WIDTH, 2);
        p.text(maskPhone(o.getRecipientPhone()), 12, WIDTH, 1);
        p.text(o.getDeliveryAddressLine(), 11, WIDTH, 2);
        p.bold(o.getDeliveryWard().getName() + ", " + o.getDeliveryWard().getProvince().getName(), 12, WIDTH, 2);
        p.line();
        p.text("FROM", 8, WIDTH, 1);
        p.text(o.getPickupContact() + ", " + maskPhone(o.getPickupPhone()), 9, WIDTH, 1);
        p.text(address(o.getPickupAddressLine(), o.getPickupWard()), 9, WIDTH, 3);
        p.text("Goods: " + GoodsType.valueOf(item.getItemType()).getLabel()
                + (item.getDescription() == null ? "" : ", " + item.getDescription()), 9, WIDTH, 1);
        p.cod(o.getCodAmount());
    }

    /** Nhãn ai cầm kiện cũng đọc được, nên chỉ in 2 số đầu và 3 số cuối: 0912345276 -> 09xxxxx276. */
    static String maskPhone(String phone) {
        if (phone.length() <= 5) return "x".repeat(phone.length());
        return phone.substring(0, 2) + "x".repeat(phone.length() - 5) + phone.substring(phone.length() - 3);
    }

    private static String address(String line, WardCatalog ward) {
        return line + ", " + ward.getName() + ", " + ward.getProvince().getName();
    }

    /** Vẽ từ trên xuống; y là đường chân của dòng chữ kế tiếp. */
    private static final class Canvas {
        private final PDPageContentStream c;
        private final PDType0Font font;
        private float x = MARGIN;
        private float y;
        private float tagRight = MARGIN + WIDTH; // mép phải của ô chữ kế tiếp trên đầu nhãn

        Canvas(PDPageContentStream c, PDType0Font font) {
            this.c = c;
            this.font = font;
        }

        void text(String raw, float size, float width, int maxLines) throws IOException {
            List<String> lines = wrap(printable(raw), size, width);
            if (lines.size() > maxLines) {
                String last = lines.get(maxLines - 1);
                lines = new ArrayList<>(lines.subList(0, maxLines - 1));
                while (width(last + "...", size) > width) last = last.substring(0, last.length() - 1);
                lines.add(last + "...");
            }
            for (String line : lines) {
                c.beginText();
                c.setFont(font, size);
                c.newLineAtOffset(x, y);
                c.showText(line);
                c.endText();
                y -= size * 1.3f;
            }
        }

        /** Font trong PDFBox chỉ có nét thường, nên tô thêm viền chữ để thành nét đậm. */
        void bold(String raw, float size, float width, int maxLines) throws IOException {
            c.setRenderingMode(RenderingMode.FILL_STROKE);
            c.setLineWidth(size * 0.035f);
            text(raw, size, width, maxLines);
            c.setRenderingMode(RenderingMode.FILL);
            c.setLineWidth(1);
        }

        void line() throws IOException {
            lineAt(y + 6);
            y -= 6;
        }

        void lineAt(float at) throws IOException {
            c.setLineWidth(0.75f);
            c.moveTo(MARGIN, at);
            c.lineTo(MARGIN + WIDTH, at);
            c.stroke();
        }

        /** Ô chữ góc trên bên phải, xếp dần sang trái. */
        void tag(String label, float top, boolean filled) throws IOException {
            float w = width(label, 11) + 14;
            box(label, 11, tagRight - w, top - 20, w, 20, filled);
            tagRight -= w + 6;
        }

        /** Ô tiền thu hộ luôn nằm sát đáy, nền đen khi phải thu tiền để người giao không bỏ sót. */
        void cod(BigDecimal amount) throws IOException {
            boolean due = amount.signum() > 0;
            box(due ? "COD " + String.format(Locale.US, "%,.0f VND", amount) : "NO COD", 17, MARGIN, MARGIN, WIDTH, 34, due);
        }

        private void box(String label, float size, float left, float bottom, float w, float h, boolean filled) throws IOException {
            c.setLineWidth(1);
            c.addRect(left, bottom, w, h);
            if (filled) c.fill();
            else c.stroke();
            float gray = filled ? 1 : 0;
            c.setNonStrokingColor(gray);
            c.setStrokingColor(gray);
            float oldX = x;
            float oldY = y;
            x = left + (w - width(label, size)) / 2;
            y = bottom + (h - size * 0.72f) / 2; // 0.72: chiều cao chữ hoa
            bold(label, size, w, 1);
            x = oldX;
            y = oldY;
            c.setNonStrokingColor(0f);
            c.setStrokingColor(0f);
        }

        void qr(BitMatrix m, float x, float bottom) throws IOException {
            float cell = QR / m.getWidth();
            for (int row = 0; row < m.getHeight(); row++) {
                for (int col = 0; col < m.getWidth(); col++) {
                    if (m.get(col, row)) c.addRect(x + col * cell, bottom + QR - (row + 1) * cell, cell, cell);
                }
            }
            c.fill();
        }

        private List<String> wrap(String text, float size, float width) throws IOException {
            List<String> lines = new ArrayList<>();
            String line = "";
            for (String word : text.split(" ")) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (width(next, size) <= width) {
                    line = next;
                    continue;
                }
                if (!line.isEmpty()) lines.add(line);
                while (width(word, size) > width) { // một từ dài hơn cả dòng
                    int cut = word.length() - 1;
                    while (width(word.substring(0, cut), size) > width) cut--;
                    lines.add(word.substring(0, cut));
                    word = word.substring(cut);
                }
                line = word;
            }
            if (!line.isEmpty()) lines.add(line);
            return lines;
        }

        private float width(String text, float size) throws IOException {
            return font.getStringWidth(text) / 1000 * size;
        }

        // PDFBox ném lỗi khi font không có ký tự (emoji, xuống dòng), nên thay trước khi vẽ
        private String printable(String raw) {
            StringBuilder out = new StringBuilder();
            Normalizer.normalize(raw, Normalizer.Form.NFC).codePoints().forEach(cp -> {
                String ch = Character.toString(cp);
                if (Character.isWhitespace(cp)) out.append(' ');
                else out.append(supported(ch) ? ch : "?");
            });
            return out.toString().trim().replaceAll(" +", " ");
        }

        private boolean supported(String ch) {
            try {
                font.encode(ch);
                return true;
            } catch (IOException | IllegalArgumentException e) {
                return false;
            }
        }
    }
}
