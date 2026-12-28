package com.example.logistics.order.service;

import com.example.logistics.entities.OrderItem;
import com.example.logistics.entities.Province;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.WardCatalog;
import com.example.logistics.entities.enums.ServiceType;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class OrderLabelWriterTest {

    @Test
    void onePagePerPackageWithVietnameseTextAndReadableQr() throws Exception {
        Province province = new Province();
        province.setName("Thành phố Hồ Chí Minh");
        WardCatalog ward = new WardCatalog();
        ward.setName("Phường Thủ Dầu Một, khu vực mở rộng phía Nam");
        ward.setProvince(province);
        ShipmentOrder o = new ShipmentOrder();
        o.setWaybillNo("KG0000000042");
        o.setServiceType(ServiceType.EXPRESS);
        o.setPackageCount((short) 2);
        o.setPickupContact("Nguyễn Văn An");
        o.setPickupPhone("0901000001");
        o.setPickupAddressLine("x".repeat(255)); // một từ dài không có chỗ ngắt
        o.setPickupWard(ward);
        o.setPickupDate(LocalDate.of(2026, 12, 20));
        o.setRecipientName("Trần Thị Bình 😀 " + "Công ty Thương mại ".repeat(7)); // font không có emoji
        o.setFragile(true);
        o.setRecipientPhone("0912345678");
        o.setDeliveryAddressLine("45 Nguyễn Huệ, tòa nhà văn phòng, ".repeat(7));
        o.setDeliveryWard(ward);
        o.setActualWeightKg(new BigDecimal("3.000"));
        o.setCodAmount(new BigDecimal("1000000.00"));
        OrderItem item = new OrderItem();
        item.setItemType("GENERAL");

        try (PDDocument doc = Loader.loadPDF(new OrderLabelWriter().write(o, item))) {
            assertThat(doc.getNumberOfPages()).isEqualTo(2);
            assertThat(new PDFTextStripper().getText(doc))
                    .contains("KG0000000042", "Package 2 / 2", "Trần Thị Bình ?", "Phường Thủ Dầu Một", "1,000,000 VND",
                            "09xxxxx678", "09xxxxx001")
                    .doesNotContain("0912345678", "0901000001");
            String save = System.getProperty("label.out"); // xem thử nhãn: -Dlabel.out=<file.png>
            if (save != null) javax.imageio.ImageIO.write(new PDFRenderer(doc).renderImageWithDPI(0, 200), "png", new java.io.File(save));
            BufferedImage img = new PDFRenderer(doc).renderImageWithDPI(0, 200);
            int[] rgb = img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
            assertThat(new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(
                    new RGBLuminanceSource(img.getWidth(), img.getHeight(), rgb)))).getText()).isEqualTo("KG0000000042");
        }
    }
}
