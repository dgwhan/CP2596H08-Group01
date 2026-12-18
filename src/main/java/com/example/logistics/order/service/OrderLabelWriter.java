package com.example.logistics.order.service;

import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.GoodsType;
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
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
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
    private static final float MARGIN = 18;
    private static final float WIDTH = PAGE.getWidth() - 2 * MARGIN;
    private static final float QR = 104;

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

    private static void draw(Canvas p, ShipmentOrder o, OrderItem item, BitMatrix qr, int n) throws IOException {
        float top = PAGE.getHeight() - MARGIN;
        p.qr(qr, MARGIN + WIDTH - QR, top - QR);
        float column = WIDTH - QR - 8;
        p.y = top - 14;
        p.text("KARGO", 16, column, 1);
        p.text(o.getWaybillNo(), 16, column, 1);
        p.text("Package " + n + " / " + o.getPackageCount(), 11, column, 1);
        p.text(o.getServiceType().name(), 11, column, 1);
        if (o.isFragile()) p.text("FRAGILE - HANDLE WITH CARE", 9, column, 2);

        p.y = top - QR - 16;
        p.line();
        p.text("From: " + o.getPickupContact() + " - " + o.getPickupPhone(), 9, WIDTH, 2);
        p.text(address(o.getPickupAddressLine(), o.getPickupWard()), 9, WIDTH, 3);
        p.line();
        p.text("To: " + o.getRecipientName(), 13, WIDTH, 2);
        p.text(o.getRecipientPhone(), 13, WIDTH, 1);
        p.text(address(o.getDeliveryAddressLine(), o.getDeliveryWard()), 11, WIDTH, 4);
        p.line();
        p.text("Goods: " + GoodsType.valueOf(item.getItemType()).getLabel()
                + (item.getDescription() == null ? "" : ", " + item.getDescription()), 9, WIDTH, 2);
        p.text("Total weight: " + o.getActualWeightKg().stripTrailingZeros().toPlainString() + " kg, pickup "
                + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(o.getPickupDate()), 9, WIDTH, 1);
        p.y -= 6;
        p.text("COD: " + String.format(Locale.US, "%,.0f VND", o.getCodAmount()), 14, WIDTH, 1);
    }

    private static String address(String line, WardCatalog ward) {
        return line + ", " + ward.getName() + ", " + ward.getProvince().getName();
    }

    /** Vẽ từ trên xuống; y là đường chân của dòng chữ kế tiếp. */
    private static final class Canvas {
        private final PDPageContentStream c;
        private final PDType0Font font;
        private float y;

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
                c.newLineAtOffset(MARGIN, y);
                c.showText(line);
                c.endText();
                y -= size * 1.3f;
            }
        }

        void line() throws IOException {
            c.moveTo(MARGIN, y + 4);
            c.lineTo(MARGIN + WIDTH, y + 4);
            c.stroke();
            y -= 12;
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
