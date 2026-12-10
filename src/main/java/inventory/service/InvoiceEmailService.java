package inventory.service;

import inventory.dao.entity.SalesOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;

import javax.activation.DataHandler;
import javax.mail.*;
import javax.mail.internet.*;
import javax.mail.util.ByteArrayDataSource;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Properties;

/**
 * Dịch vụ gửi Hóa đơn điện tử GTGT thực tế qua Gmail SMTP (STARTTLS cổng 587).
 * - Khi cấu hình MAIL_USERNAME và MAIL_PASSWORD (App Password 16 ký tự của Google):
 *   gửi email HTML chuyên nghiệp kèm file đính kèm HoaDon-GTGT-DH-xxxx.html tới Gmail thật.
 * - Khi chưa cấu hình biến môi trường: tự động chuyển sang chế độ thông báo an toàn (không lỗi app).
 */
@Service
public class InvoiceEmailService {
    private static final Logger log = LoggerFactory.getLogger(InvoiceEmailService.class);
    private static final DateTimeFormatter SENT_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final OrderDocumentService documentService;
    private final SpringTemplateEngine templateEngine;

    @Value("${app.mail.host:smtp.gmail.com}")
    private String smtpHost = "smtp.gmail.com";

    @Value("${app.mail.port:587}")
    private int smtpPort = 587;

    @Value("${app.mail.username:}")
    private String mailUsername = "";

    @Value("${app.mail.password:}")
    private String mailPassword = "";

    @Value("${app.mail.from-name:Inventory Pro Store}")
    private String mailFromName = "Inventory Pro Store";

    @Autowired
    public InvoiceEmailService(OrderDocumentService documentService,
                               @Autowired(required = false) SpringTemplateEngine templateEngine) {
        this.documentService = documentService;
        this.templateEngine = templateEngine;
    }

    public static class EmailDispatchResult {
        private final boolean success;
        private final boolean realEmailSent;
        private final String email;
        private final String invoiceCode;
        private final String orderCode;
        private final String sentAt;
        private final String message;

        public EmailDispatchResult(boolean success, boolean realEmailSent, String email,
                                   String invoiceCode, String orderCode, String sentAt, String message) {
            this.success = success;
            this.realEmailSent = realEmailSent;
            this.email = email;
            this.invoiceCode = invoiceCode;
            this.orderCode = orderCode;
            this.sentAt = sentAt;
            this.message = message;
        }

        public boolean isSuccess() { return success; }
        public boolean isRealEmailSent() { return realEmailSent; }
        public String getEmail() { return email; }
        public String getInvoiceCode() { return invoiceCode; }
        public String getOrderCode() { return orderCode; }
        public String getSentAt() { return sentAt; }
        public String getMessage() { return message; }
    }

    public boolean isSmtpConfigured() {
        return mailUsername != null && !mailUsername.trim().isEmpty()
                && mailPassword != null && !mailPassword.replaceAll("\\s+", "").isEmpty();
    }

    public EmailDispatchResult sendVatInvoiceEmail(SalesOrder order, String requestedEmail) {
        OrderDocumentService.OrderDocumentView doc = documentService.buildDocumentView(order);
        String targetEmail = (requestedEmail != null && !requestedEmail.trim().isEmpty())
                ? requestedEmail.trim()
                : doc.getCustomerEmail();
        String sentAt = SENT_FMT.format(ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));

        if (!documentService.isValidEmail(targetEmail)) {
            return new EmailDispatchResult(false, false, targetEmail, doc.getInvoiceCode(),
                    order.getOrderCode(), sentAt,
                    "Địa chỉ Gmail không hợp lệ. Vui lòng nhập đúng định dạng (ví dụ: tenban@gmail.com).");
        }

        if (!isSmtpConfigured()) {
            log.info("Gmail SMTP not configured -> demo notification invoice={} order={} to={}",
                    doc.getInvoiceCode(), order.getOrderCode(), targetEmail);
            return new EmailDispatchResult(true, false, targetEmail, doc.getInvoiceCode(),
                    order.getOrderCode(), sentAt,
                    "Đã ghi nhận thông báo Hóa đơn " + doc.getInvoiceCode() + " cho Gmail " + targetEmail
                            + " (chưa cấu hình MAIL_USERNAME / MAIL_PASSWORD nên chưa gửi thư SMTP thật).");
        }

        String senderUser = mailUsername.trim();
        // Google App Password thường được copy có dấu cách (xxxx xxxx xxxx xxxx) -> tự loại bỏ khoảng trắng
        String senderPass = mailPassword.replaceAll("\\s+", "");

        try {
            Properties props = new Properties();
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
            props.put("mail.smtp.host", smtpHost);
            props.put("mail.smtp.port", String.valueOf(smtpPort));
            props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
            props.put("mail.smtp.ssl.trust", smtpHost);
            props.put("mail.smtp.connectiontimeout", "10000");
            props.put("mail.smtp.timeout", "12000");
            props.put("mail.smtp.writetimeout", "12000");

            Session mailSession = Session.getInstance(props, new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(senderUser, senderPass);
                }
            });

            MimeMessage msg = new MimeMessage(mailSession);
            msg.setFrom(new InternetAddress(senderUser, mailFromName, StandardCharsets.UTF_8.name()));
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(targetEmail, false));
            msg.setSubject("[Inventory Pro Store] Hóa đơn điện tử GTGT " + doc.getInvoiceCode() + " - Đơn " + order.getOrderCode(),
                    StandardCharsets.UTF_8.name());

            MimeMultipart multipart = new MimeMultipart("mixed");

            // Part 1: Rich HTML Email Body
            MimeBodyPart htmlBody = new MimeBodyPart();
            htmlBody.setContent(buildEmailBodyHtml(doc), "text/html; charset=UTF-8");
            multipart.addBodyPart(htmlBody);

            // Part 2: Standalone A4 VAT Invoice HTML Attachment
            String attachmentHtml = renderStandaloneInvoiceHtml(doc);
            if (attachmentHtml != null && !attachmentHtml.isEmpty()) {
                MimeBodyPart attachment = new MimeBodyPart();
                ByteArrayDataSource ds = new ByteArrayDataSource(
                        attachmentHtml.getBytes(StandardCharsets.UTF_8), "text/html; charset=UTF-8");
                attachment.setDataHandler(new DataHandler(ds));
                attachment.setFileName("HoaDon-GTGT-" + order.getOrderCode() + ".html");
                multipart.addBodyPart(attachment);
            }

            msg.setContent(multipart);
            Transport.send(msg);

            log.info("Sent REAL Gmail SMTP VAT invoice={} order={} from={} to={}",
                    doc.getInvoiceCode(), order.getOrderCode(), senderUser, targetEmail);
            return new EmailDispatchResult(true, true, targetEmail, doc.getInvoiceCode(),
                    order.getOrderCode(), sentAt,
                    "Đã gửi email thật kèm Hóa đơn điện tử " + doc.getInvoiceCode() + " tới Gmail " + targetEmail + " thành công!");
        } catch (AuthenticationFailedException ex) {
            log.warn("Gmail SMTP authentication failed for user={}: {}", senderUser, ex.getMessage());
            return new EmailDispatchResult(false, false, targetEmail, doc.getInvoiceCode(),
                    order.getOrderCode(), sentAt,
                    "Đăng nhập Gmail SMTP thất bại. Hãy kiểm tra lại MAIL_USERNAME và Mật khẩu ứng dụng (App Password 16 ký tự).");
        } catch (Exception ex) {
            log.warn("Failed to send Gmail SMTP invoice={} to={}: {}", doc.getInvoiceCode(), targetEmail, ex.getMessage());
            return new EmailDispatchResult(false, false, targetEmail, doc.getInvoiceCode(),
                    order.getOrderCode(), sentAt,
                    "Không gửi được email qua Gmail SMTP: " + ex.getMessage());
        }
    }

    private String renderStandaloneInvoiceHtml(OrderDocumentService.OrderDocumentView doc) {
        if (templateEngine == null) {
            return null;
        }
        try {
            Context ctx = new Context(new Locale("vi", "VN"));
            ctx.setVariable("doc", doc);
            ctx.setVariable("downloadMode", true);
            return templateEngine.process("documents/enterprise-vat-invoice", ctx);
        } catch (Exception ex) {
            log.warn("Could not render attachment HTML for {}: {}", doc.getInvoiceCode(), ex.getMessage());
            return null;
        }
    }

    private String buildEmailBodyHtml(OrderDocumentService.OrderDocumentView doc) {
        StringBuilder rows = new StringBuilder();
        for (OrderDocumentService.InvoiceLineItem item : doc.getLineItems()) {
            rows.append("<tr>")
                    .append("<td style='padding:10px;border-bottom:1px solid #e2e8f0;color:#0f172a;font-weight:600;'>")
                    .append(esc(item.getProductName()))
                    .append("<div style='font-size:11.5px;color:#64748b;font-weight:400;margin-top:3px;'>SKU: ")
                    .append(esc(item.getProductCode()))
                    .append(" &middot; <span style='color:#0369a1;font-family:Consolas,monospace;font-weight:600;'>")
                    .append(esc(item.getSerialCode()))
                    .append("</span> &middot; BH ").append(item.getWarrantyMonths()).append(" tháng</div></td>")
                    .append("<td style='padding:10px;border-bottom:1px solid #e2e8f0;text-align:center;'>").append(item.getQty()).append("</td>")
                    .append("<td style='padding:10px;border-bottom:1px solid #e2e8f0;text-align:right;font-weight:600;white-space:nowrap;'>")
                    .append(fmtVnd(item.getLineTotal())).append(" ₫</td>")
                    .append("</tr>");
        }

        return "<!doctype html><html lang='vi'><body style='margin:0;padding:24px;background:#f1f5f9;font-family:Arial,Helvetica,sans-serif;color:#1e293b;'>"
                + "<div style='max-width:650px;margin:0 auto;background:#ffffff;border-radius:14px;overflow:hidden;border:1px solid #dbe2ec;box-shadow:0 8px 24px rgba(15,23,42,0.06);'>"
                + "<div style='background:linear-gradient(135deg,#0c1b33,#13325b 55%,#0071e3);padding:24px 28px;color:#ffffff;border-bottom:3px solid #c59b43;'>"
                + "<div style='font-size:11.5px;letter-spacing:0.1em;text-transform:uppercase;color:#fde68a;font-weight:700;'>INVENTORY PRO STORE &middot; HÓA ĐƠN ĐIỆN TỬ GTGT (TT78/NĐ123)</div>"
                + "<h1 style='margin:6px 0 4px;font-size:21px;letter-spacing:-0.01em;'>Hóa đơn " + esc(doc.getInvoiceCode()) + "</h1>"
                + "<div style='font-size:13px;color:#dbeafe;'>Đơn hàng <strong>" + esc(doc.getOrder().getOrderCode()) + "</strong> &middot; Ngày lập " + esc(doc.getIssuedDateFormatted()) + "</div>"
                + "</div>"
                + "<div style='padding:24px 28px;'>"
                + "<p style='margin:0 0 12px;font-size:14px;'>Kính chào <strong>" + esc(doc.getOrder().getReceiverName()) + "</strong>,</p>"
                + "<p style='margin:0 0 18px;font-size:13.5px;line-height:1.6;color:#334155;'>Cảm ơn Quý khách đã mua sắm tại <strong>Inventory Pro Store</strong>. "
                + "Hóa đơn Giá trị gia tăng (VAT 10%) đã được ký số điện tử và đính kèm bản đầy đủ chuẩn A4 ngay trong email này.</p>"
                + "<div style='background:#f8fafc;border:1px solid #e2e8f0;border-left:4px solid #0071e3;border-radius:8px;padding:12px 16px;margin-bottom:18px;font-size:12.5px;line-height:1.65;'>"
                + "<div><strong>Mẫu số - Ký hiệu:</strong> " + esc(doc.getInvoiceFormNo() + "-" + doc.getInvoiceSerial()) + " &middot; <strong>Số HĐ:</strong> <span style='color:#b91c1c;font-weight:700;'>" + esc(doc.getInvoiceNumber()) + "</span></div>"
                + "<div><strong>Mã của Cơ quan Thuế (CQT):</strong> <span style='font-family:Consolas,monospace;color:#0f172a;'>" + esc(doc.getTaxAuthorityCode()) + "</span></div>"
                + "<div><strong>Chữ ký số hợp lệ (Cert):</strong> <span style='font-family:Consolas,monospace;color:#15803d;'>" + esc(doc.getCertificateSerial()) + "</span> &middot; Ký lúc " + esc(doc.getSignedAtFormatted()) + "</div>"
                + "<div><strong>Trạng thái thanh toán:</strong> <span style='color:#15803d;font-weight:700;'>" + esc(doc.getOrder().getPaymentStatusLabel()) + "</span> (" + esc(doc.getOrder().getPaymentMethodLabel()) + ")</div>"
                + "</div>"
                + "<table style='width:100%;border-collapse:collapse;font-size:13px;margin-bottom:16px;'>"
                + "<thead><tr style='background:#0f172a;color:#ffffff;'>"
                + "<th style='padding:9px 10px;text-align:left;'>Sản phẩm &amp; IMEI/Serial</th>"
                + "<th style='padding:9px 10px;text-align:center;'>SL</th>"
                + "<th style='padding:9px 10px;text-align:right;'>Thành tiền</th>"
                + "</tr></thead><tbody>" + rows + "</tbody></table>"
                + "<table style='width:100%;border-collapse:collapse;background:#eff6ff;border:1px solid #bfdbfe;border-radius:10px;font-size:13px;'>"
                + "<tr><td style='padding:10px 14px 4px;color:#334155;'>Cộng tiền hàng chưa VAT:</td><td style='padding:10px 14px 4px;text-align:right;font-weight:700;color:#0f172a;'>" + fmtVnd(doc.getNetBeforeVat()) + " ₫</td></tr>"
                + "<tr><td style='padding:4px 14px 8px;color:#334155;'>Tiền thuế GTGT (10%):</td><td style='padding:4px 14px 8px;text-align:right;font-weight:700;color:#0f172a;'>" + fmtVnd(doc.getVatAmount()) + " ₫</td></tr>"
                + "<tr><td style='padding:10px 14px 4px;border-top:1px solid #93c5fd;font-size:15px;font-weight:800;color:#991b1b;'>Tổng cộng tiền thanh toán:</td><td style='padding:10px 14px 4px;border-top:1px solid #93c5fd;text-align:right;font-size:16px;font-weight:800;color:#991b1b;'>" + fmtVnd(doc.getTotalAmount()) + " ₫</td></tr>"
                + "<tr><td colspan='2' style='padding:2px 14px 12px;font-size:12px;color:#334155;font-style:italic;'>Số tiền viết bằng chữ: " + esc(doc.getAmountInWords()) + "</td></tr>"
                + "</table>"
                + "<p style='margin:18px 0 0;font-size:12.5px;color:#64748b;line-height:1.6;'>"
                + "Quý khách có thể mở file đính kèm <strong>HoaDon-GTGT-" + esc(doc.getOrder().getOrderCode()) + ".html</strong> để xem bản hóa đơn đầy đủ chuẩn A4 hoặc in/lưu PDF.<br/>"
                + "Kho xuất: <strong>" + esc(doc.getDispatchWarehouse()) + "</strong> &middot; Hotline bảo hành 24/7: <strong>" + esc(doc.getCompanyHotline()) + "</strong> &middot; <a href='" + esc(doc.getCompanyWebsite()) + "' style='color:#0071e3;'>" + esc(doc.getCompanyWebsite()) + "</a>"
                + "</p></div></div></body></html>";
    }

    private String fmtVnd(java.math.BigDecimal v) {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.US);
        sym.setGroupingSeparator(',');
        return new DecimalFormat("#,##0", sym).format(v != null ? v : java.math.BigDecimal.ZERO);
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
