package inventory.service;

import inventory.dao.entity.SalesOrder;
import inventory.dao.entity.SalesOrderItem;
import inventory.utils.constant;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chuẩn hóa dữ liệu Phiếu Đơn Hàng doanh nghiệp và Hóa Đơn Điện Tử GTGT (chuẩn TT78/NĐ123):
 * - Tách thuế GTGT 10% chính xác từng đồng (không lệch làm tròn)
 * - Tự động đọc số tiền bằng chữ tiếng Việt chuẩn kế toán
 * - Sinh mã số hóa đơn điện tử, ký hiệu mẫu số, mã cơ quan thuế & kiểm tra điều kiện xuất hóa đơn
 */
@Service
public class OrderDocumentService {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DTS_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final BigDecimal VAT_DIVISOR = new BigDecimal("1.10");

    public static final String COMPANY_NAME = "CÔNG TY TNHH CÔNG NGHỆ INVENTORY PRO STORE";
    public static final String COMPANY_BRAND = "INVENTORY PRO STORE — APPLE CHÍNH HÃNG VN/A";
    public static final String COMPANY_TAX_CODE = "0109881610";
    public static final String COMPANY_ADDRESS = "Số 141 Chiến Thắng, Xã Tân Triều, Huyện Thanh Trì, TP. Hà Nội, Việt Nam";
    public static final String COMPANY_HOTLINE = "1800 6868";
    public static final String COMPANY_EMAIL = "billing@quocdev.cv";
    public static final String COMPANY_WEBSITE = "https://quocdev.cv";
    public static final String COMPANY_BANK = "MB Bank (Ngân hàng Quân đội) — STK: 038816102026";

    private static final String[] DIGITS = {
            "không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"
    };
    private static final String[] SCALES = {"", "nghìn", "triệu", "tỷ", "nghìn tỷ", "triệu tỷ"};

    public static class InvoiceLineItem {
        private final int index;
        private final String productCode;
        private final String productName;
        private final String serialCode;
        private final int warrantyMonths;
        private final int qty;
        private final BigDecimal unitPrice;
        private final BigDecimal lineTotal;
        private final BigDecimal unitPriceBeforeVat;
        private final BigDecimal lineTotalBeforeVat;

        public InvoiceLineItem(int index, String productCode, String productName, String serialCode, int warrantyMonths,
                               int qty, BigDecimal unitPrice, BigDecimal lineTotal,
                               BigDecimal unitPriceBeforeVat, BigDecimal lineTotalBeforeVat) {
            this.index = index;
            this.productCode = productCode;
            this.productName = productName;
            this.serialCode = serialCode;
            this.warrantyMonths = warrantyMonths;
            this.qty = qty;
            this.unitPrice = unitPrice;
            this.lineTotal = lineTotal;
            this.unitPriceBeforeVat = unitPriceBeforeVat;
            this.lineTotalBeforeVat = lineTotalBeforeVat;
        }

        public int getIndex() { return index; }
        public String getProductCode() { return productCode; }
        public String getProductName() { return productName; }
        public String getSerialCode() { return serialCode; }
        public int getWarrantyMonths() { return warrantyMonths; }
        public int getQty() { return qty; }
        public BigDecimal getUnitPrice() { return unitPrice; }
        public BigDecimal getLineTotal() { return lineTotal; }
        public BigDecimal getUnitPriceBeforeVat() { return unitPriceBeforeVat; }
        public BigDecimal getLineTotalBeforeVat() { return lineTotalBeforeVat; }
    }

    public static class OrderDocumentView {
        private final SalesOrder order;
        private final String invoiceFormNo;
        private final String invoiceSerial;
        private final String invoiceNumber;
        private final String invoiceCode;
        private final String taxAuthorityCode;
        private final String dispatchCode;
        private final String dispatchWarehouse;
        private final String deliveryMethodLabel;
        private final String certificateSerial;
        private final String signedAtFormatted;
        private final String createdAtFormatted;
        private final String issuedDateFormatted;
        private final int issuedDay;
        private final int issuedMonth;
        private final int issuedYear;
        private final boolean invoiceEligible;
        private final boolean paymentVerified;
        private final List<InvoiceLineItem> lineItems;
        private final int totalQty;
        private final BigDecimal subtotal;
        private final BigDecimal discountAmount;
        private final BigDecimal totalAmount;
        private final BigDecimal subtotalBeforeVat;
        private final BigDecimal discountBeforeVat;
        private final BigDecimal netBeforeVat;
        private final BigDecimal vatAmount;
        private final String amountInWords;
        private final String customerEmail;

        public OrderDocumentView(SalesOrder order, String invoiceFormNo, String invoiceSerial,
                                 String invoiceNumber, String invoiceCode, String taxAuthorityCode,
                                 String dispatchCode, String dispatchWarehouse, String deliveryMethodLabel,
                                 String certificateSerial, String signedAtFormatted,
                                 String createdAtFormatted, String issuedDateFormatted,
                                 int issuedDay, int issuedMonth, int issuedYear,
                                 boolean invoiceEligible, boolean paymentVerified,
                                 List<InvoiceLineItem> lineItems, int totalQty,
                                 BigDecimal subtotal, BigDecimal discountAmount, BigDecimal totalAmount,
                                 BigDecimal subtotalBeforeVat, BigDecimal discountBeforeVat,
                                 BigDecimal netBeforeVat, BigDecimal vatAmount,
                                 String amountInWords, String customerEmail) {
            this.order = order;
            this.invoiceFormNo = invoiceFormNo;
            this.invoiceSerial = invoiceSerial;
            this.invoiceNumber = invoiceNumber;
            this.invoiceCode = invoiceCode;
            this.taxAuthorityCode = taxAuthorityCode;
            this.dispatchCode = dispatchCode;
            this.dispatchWarehouse = dispatchWarehouse;
            this.deliveryMethodLabel = deliveryMethodLabel;
            this.certificateSerial = certificateSerial;
            this.signedAtFormatted = signedAtFormatted;
            this.createdAtFormatted = createdAtFormatted;
            this.issuedDateFormatted = issuedDateFormatted;
            this.issuedDay = issuedDay;
            this.issuedMonth = issuedMonth;
            this.issuedYear = issuedYear;
            this.invoiceEligible = invoiceEligible;
            this.paymentVerified = paymentVerified;
            this.lineItems = lineItems;
            this.totalQty = totalQty;
            this.subtotal = subtotal;
            this.discountAmount = discountAmount;
            this.totalAmount = totalAmount;
            this.subtotalBeforeVat = subtotalBeforeVat;
            this.discountBeforeVat = discountBeforeVat;
            this.netBeforeVat = netBeforeVat;
            this.vatAmount = vatAmount;
            this.amountInWords = amountInWords;
            this.customerEmail = customerEmail;
        }

        public SalesOrder getOrder() { return order; }
        public String getCompanyName() { return COMPANY_NAME; }
        public String getCompanyBrand() { return COMPANY_BRAND; }
        public String getCompanyTaxCode() { return COMPANY_TAX_CODE; }
        public String getCompanyAddress() { return COMPANY_ADDRESS; }
        public String getCompanyHotline() { return COMPANY_HOTLINE; }
        public String getCompanyEmail() { return COMPANY_EMAIL; }
        public String getCompanyWebsite() { return COMPANY_WEBSITE; }
        public String getCompanyBank() { return COMPANY_BANK; }
        public String getInvoiceFormNo() { return invoiceFormNo; }
        public String getInvoiceSerial() { return invoiceSerial; }
        public String getInvoiceNumber() { return invoiceNumber; }
        public String getInvoiceCode() { return invoiceCode; }
        public String getTaxAuthorityCode() { return taxAuthorityCode; }
        public String getDispatchCode() { return dispatchCode; }
        public String getDispatchWarehouse() { return dispatchWarehouse; }
        public String getDeliveryMethodLabel() { return deliveryMethodLabel; }
        public String getCertificateSerial() { return certificateSerial; }
        public String getSignedAtFormatted() { return signedAtFormatted; }
        public char[] getCompanyTaxDigits() { return COMPANY_TAX_CODE.toCharArray(); }
        public String getCreatedAtFormatted() { return createdAtFormatted; }
        public String getIssuedDateFormatted() { return issuedDateFormatted; }
        public int getIssuedDay() { return issuedDay; }
        public int getIssuedMonth() { return issuedMonth; }
        public int getIssuedYear() { return issuedYear; }
        public boolean isInvoiceEligible() { return invoiceEligible; }
        public boolean isPaymentVerified() { return paymentVerified; }
        public List<InvoiceLineItem> getLineItems() { return lineItems; }
        public int getTotalQty() { return totalQty; }
        public BigDecimal getSubtotal() { return subtotal; }
        public BigDecimal getDiscountAmount() { return discountAmount; }
        public BigDecimal getTotalAmount() { return totalAmount; }
        public BigDecimal getSubtotalBeforeVat() { return subtotalBeforeVat; }
        public BigDecimal getDiscountBeforeVat() { return discountBeforeVat; }
        public BigDecimal getNetBeforeVat() { return netBeforeVat; }
        public BigDecimal getVatAmount() { return vatAmount; }
        public String getAmountInWords() { return amountInWords; }
        public String getCustomerEmail() { return customerEmail; }
    }

    public boolean isInvoiceEligible(SalesOrder order) {
        if (order == null || constant.ORDER_CANCELLED.equals(order.getStatus())) {
            return false;
        }
        return constant.PAY_PAID.equals(order.getPaymentStatus());
    }

    public OrderDocumentView buildDocumentView(SalesOrder order) {
        Instant created = order.getCreateDate() != null ? order.getCreateDate() : Instant.now();
        Instant issued = order.getUpdateDate() != null ? order.getUpdateDate() : created;
        ZonedDateTime createdVn = created.atZone(VN_ZONE);
        ZonedDateTime issuedVn = issued.atZone(VN_ZONE);

        int idSeed = order.getId() != null ? order.getId() : 1;
        String invoiceNumber = String.format("%08d", idSeed);
        String cleanCode = order.getOrderCode() != null ? order.getOrderCode().trim() : ("DH-" + idSeed);
        String invoiceCode = "HD-GTGT-" + cleanCode;
        String dispatchCode = "XK-" + cleanCode;
        String taxHash = String.format("%06X", Math.abs((cleanCode + "-" + idSeed).hashCode()) & 0xFFFFFF);
        String taxAuthorityCode = "M1-" + (issuedVn.getYear() % 100) + "-IP" + invoiceNumber.substring(4) + "-" + taxHash;
        String certificateSerial = "54010988161026" + taxHash;
        String dispatchWarehouse = resolveDispatchWarehouse(order);
        String deliveryMethodLabel = resolveDeliveryMethod(order);

        BigDecimal totalAmount = order.getTotalAmount() != null ? order.getTotalAmount().setScale(0, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal subtotal = order.getSubtotal() != null ? order.getSubtotal().setScale(0, RoundingMode.HALF_UP) : totalAmount;
        BigDecimal discountAmount = order.getDiscountAmount() != null ? order.getDiscountAmount().setScale(0, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        BigDecimal netBeforeVat = totalAmount.divide(VAT_DIVISOR, 0, RoundingMode.HALF_UP);
        BigDecimal vatAmount = totalAmount.subtract(netBeforeVat).max(BigDecimal.ZERO);
        BigDecimal discountBeforeVat = discountAmount.divide(VAT_DIVISOR, 0, RoundingMode.HALF_UP);
        BigDecimal subtotalBeforeVat = netBeforeVat.add(discountBeforeVat);

        List<InvoiceLineItem> lines = new ArrayList<>();
        int totalQty = 0;
        if (order.getItems() != null) {
            int idx = 1;
            BigDecimal sumLineBeforeVat = BigDecimal.ZERO;
            int totalItems = order.getItems().size();
            for (SalesOrderItem it : order.getItems()) {
                int qty = it.getQty() != null ? Math.max(1, it.getQty()) : 1;
                totalQty += qty;
                BigDecimal unit = it.getUnitPrice() != null ? it.getUnitPrice().setScale(0, RoundingMode.HALF_UP) : BigDecimal.ZERO;
                BigDecimal line = it.getLineTotal() != null ? it.getLineTotal().setScale(0, RoundingMode.HALF_UP) : unit.multiply(BigDecimal.valueOf(qty));
                BigDecimal unitNet = unit.divide(VAT_DIVISOR, 0, RoundingMode.HALF_UP);
                BigDecimal lineNet;
                if (idx == totalItems) {
                    lineNet = subtotalBeforeVat.subtract(sumLineBeforeVat).max(BigDecimal.ZERO);
                } else {
                    lineNet = line.divide(VAT_DIVISOR, 0, RoundingMode.HALF_UP);
                    sumLineBeforeVat = sumLineBeforeVat.add(lineNet);
                }
                String sku = it.getProductCode() != null ? it.getProductCode() : "";
                String serialCode = generateDeviceSerial(sku, idSeed, idx);
                lines.add(new InvoiceLineItem(
                        idx++,
                        sku,
                        it.getProductName() != null ? it.getProductName() : "Sản phẩm Apple",
                        serialCode,
                        it.getWarrantyMonths() != null ? it.getWarrantyMonths() : 12,
                        qty,
                        unit,
                        line,
                        unitNet,
                        lineNet
                ));
            }
        }

        String email = (order.getCustomer() != null && order.getCustomer().getEmail() != null)
                ? order.getCustomer().getEmail().trim()
                : "";

        boolean eligible = isInvoiceEligible(order);
        boolean verified = constant.PAY_PAID.equals(order.getPaymentStatus());

        return new OrderDocumentView(
                order,
                "1",
                "1C26TIP",
                invoiceNumber,
                invoiceCode,
                taxAuthorityCode,
                dispatchCode,
                dispatchWarehouse,
                deliveryMethodLabel,
                certificateSerial,
                DTS_FMT.format(issuedVn) + " (GMT+7)",
                DT_FMT.format(createdVn),
                DATE_FMT.format(issuedVn),
                issuedVn.getDayOfMonth(),
                issuedVn.getMonthValue(),
                issuedVn.getYear(),
                eligible,
                verified,
                lines,
                totalQty,
                subtotal,
                discountAmount,
                totalAmount,
                subtotalBeforeVat,
                discountBeforeVat,
                netBeforeVat,
                vatAmount,
                toVietnameseWords(totalAmount),
                email
        );
    }

    public boolean isValidEmail(String email) {
        if (email == null) return false;
        String trimmed = email.trim();
        return trimmed.length() >= 5 && trimmed.length() <= 120
                && trimmed.matches("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");
    }

    private String resolveDispatchWarehouse(SalesOrder order) {
        String combined = ((order.getShippingAddress() != null ? order.getShippingAddress() : "") + " "
                + (order.getNote() != null ? order.getNote() : "")).toLowerCase(Locale.ROOT);
        if (combined.contains("hồ chí minh") || combined.contains("tp.hcm") || combined.contains("quận 1") || combined.contains("sài gòn")) {
            return "Kho Khu vực TP.HCM (Quận 1)";
        }
        if (combined.contains("đà nẵng") || combined.contains("hải châu")) {
            return "Kho Khu vực Đà Nẵng (Hải Châu)";
        }
        return "Kho Trung tâm Hà Nội (Thanh Trì)";
    }

    private String resolveDeliveryMethod(SalesOrder order) {
        String note = order.getNote() != null ? order.getNote().toLowerCase(Locale.ROOT) : "";
        if (note.contains("showroom") || note.contains("tại quầy")) {
            return "Nhận trực tiếp tại Showroom";
        }
        if (note.contains("hỏa tốc") || note.contains("2h")) {
            return "Giao hỏa tốc 2H tận nơi";
        }
        return "Giao hàng tiêu chuẩn tận nơi";
    }

    private String generateDeviceSerial(String sku, int orderId, int lineIdx) {
        String upper = sku != null ? sku.toUpperCase(Locale.ROOT) : "";
        int seed = Math.abs((upper + ":" + orderId + ":" + lineIdx).hashCode());
        if (upper.startsWith("IP") && !upper.startsWith("IPAD")) {
            long suffix = 100000000L + (seed % 899999999L);
            return "IMEI 359482" + suffix;
        }
        if (upper.startsWith("MB") || upper.startsWith("IPAD")) {
            String hex = String.format("%06X", seed & 0xFFFFFF);
            return "SN C02IP" + hex + "VNA";
        }
        return "SN ACC-" + String.format("%06d", seed % 999999);
    }

    /**
     * Đọc số tiền VND thành chữ tiếng Việt chuẩn kế toán doanh nghiệp.
     */
    public static String toVietnameseWords(BigDecimal amount) {
        if (amount == null) {
            return "Không đồng";
        }
        long n = amount.setScale(0, RoundingMode.HALF_UP).longValue();
        if (n <= 0) {
            return "Không đồng";
        }

        List<Integer> groups = new ArrayList<>();
        while (n > 0) {
            groups.add((int) (n % 1000));
            n /= 1000;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = groups.size() - 1; i >= 0; i--) {
            int g = groups.get(i);
            if (g == 0) continue;
            boolean needFullHundreds = (i < groups.size() - 1);
            String chunk = readThreeDigits(g, needFullHundreds);
            if (sb.length() > 0) sb.append(' ');
            sb.append(chunk);
            if (i > 0 && i < SCALES.length) {
                sb.append(' ').append(SCALES[i]);
            }
        }

        String raw = sb.toString().trim().replaceAll("\\s+", " ");
        if (raw.isEmpty()) return "Không đồng";
        return raw.substring(0, 1).toUpperCase(new Locale("vi", "VN")) + raw.substring(1) + " đồng chẵn";
    }

    private static String readThreeDigits(int num, boolean fullHundreds) {
        int hundreds = num / 100;
        int tens = (num % 100) / 10;
        int ones = num % 10;

        StringBuilder sb = new StringBuilder();
        if (hundreds > 0 || fullHundreds) {
            sb.append(DIGITS[hundreds]).append(" trăm");
        }
        if (tens == 0) {
            if (ones > 0) {
                if (sb.length() > 0) sb.append(" lẻ ");
                sb.append(DIGITS[ones]);
            }
        } else if (tens == 1) {
            if (sb.length() > 0) sb.append(' ');
            sb.append("mười");
            if (ones == 5) {
                sb.append(" lăm");
            } else if (ones > 0) {
                sb.append(' ').append(DIGITS[ones]);
            }
        } else {
            if (sb.length() > 0) sb.append(' ');
            sb.append(DIGITS[tens]).append(" mươi");
            if (ones == 1) {
                sb.append(" mốt");
            } else if (ones == 4) {
                sb.append(" tư");
            } else if (ones == 5) {
                sb.append(" lăm");
            } else if (ones > 0) {
                sb.append(' ').append(DIGITS[ones]);
            }
        }
        return sb.toString().trim();
    }
}
