package inventory.service;

import inventory.dao.InvoiceDAO;
import inventory.dao.entity.Invoice;
import inventory.dao.entity.ProductInfo;
import inventory.dao.SupplierDAO;
import inventory.dao.entity.Supplier;
import inventory.dao.productInfoDA0;
import inventory.model.paging;
import inventory.utils.constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Transactional
@Service
public class InvoiceService {
    private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);

    private final InvoiceDAO invoiceDAO;
    private final HistoryService historyService;
    private final ProductinStockService productInStockService;
    private final productInfoDA0 productInfoDAO;
    private final SupplierDAO supplierDAO;

    public InvoiceService(InvoiceDAO invoiceDAO,
                          HistoryService historyService,
                          ProductinStockService productInStockService,
                          productInfoDA0 productInfoDAO, SupplierDAO supplierDAO) {
        this.invoiceDAO = invoiceDAO;
        this.historyService = historyService;
        this.productInStockService = productInStockService;
        this.productInfoDAO = productInfoDAO;
        this.supplierDAO = supplierDAO;
    }

    public void saveInvoice(Invoice invoice) throws Exception {
        validateQuantityAndPrice(invoice);
        ProductInfo managedProduct = resolveProduct(invoice);
        invoice.setProduct(managedProduct);
        invoice.setSupplier(resolveSupplier(invoice));

        boolean isReceipt = Integer.valueOf(constant.MSG_GOODS_RECIEPT).equals(invoice.getType());
        int delta = isReceipt ? invoice.getQty() : -invoice.getQty();

        // Điều chỉnh tồn kho trước: nếu xuất vượt tồn -> ném lỗi & rollback toàn bộ
        productInStockService.adjustStock(managedProduct, delta, invoice.getPrice(), isReceipt);

        Instant now = Instant.now();
        invoice.setCreateDate(now);
        invoice.setUpdateDate(now);
        invoice.setActiveFlag(1);
        invoiceDAO.save(invoice);

        historyService.Save(invoice, constant.ACTION_ADD);
        log.info("Saved invoice code={} type={} qty={}", invoice.getCode(), invoice.getType(), invoice.getQty());
    }

    public void Update(Invoice formInvoice) throws Exception {
        validateQuantityAndPrice(formInvoice);
        Invoice existing = invoiceDAO.findById(Invoice.class, formInvoice.getId());
        if (existing == null || !Integer.valueOf(1).equals(existing.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy phiếu cần cập nhật.");
        }

        ProductInfo newProduct = resolveProduct(formInvoice);
        boolean isReceipt = Integer.valueOf(constant.MSG_GOODS_RECIEPT).equals(existing.getType());
        int sign = isReceipt ? 1 : -1;

        if (existing.getProduct().getId().equals(newProduct.getId())) {
            // Cùng sản phẩm: chỉ cộng/trừ phần chênh lệch (mới - cũ)
            int diff = (formInvoice.getQty() - existing.getQty()) * sign;
            productInStockService.adjustStock(newProduct, diff, formInvoice.getPrice(), isReceipt);
        } else {
            // Đổi sang sản phẩm khác: hoàn tác sản phẩm cũ, áp dụng sản phẩm mới
            productInStockService.adjustStock(existing.getProduct(), -existing.getQty() * sign, null, false);
            productInStockService.adjustStock(newProduct, formInvoice.getQty() * sign, formInvoice.getPrice(), isReceipt);
        }

        existing.setCode(formInvoice.getCode());
        existing.setProduct(newProduct);
        existing.setSupplier(resolveSupplier(formInvoice));
        existing.setQty(formInvoice.getQty());
        existing.setPrice(formInvoice.getPrice());
        existing.setUpdateDate(Instant.now());

        invoiceDAO.update(existing);
        historyService.Save(existing, constant.ACTION_EDIT);
    }

    public void delete(Invoice invoice) throws Exception {
        Invoice existing = invoiceDAO.findById(Invoice.class, invoice.getId());
        if (existing == null || !Integer.valueOf(1).equals(existing.getActiveFlag())) {
            return;
        }

        // Hoàn trả tồn kho khi xóa phiếu (xóa phiếu nhập -> trừ tồn; xóa phiếu xuất -> cộng trả lại tồn)
        boolean isReceipt = Integer.valueOf(constant.MSG_GOODS_RECIEPT).equals(existing.getType());
        int revertDelta = isReceipt ? -existing.getQty() : existing.getQty();
        productInStockService.adjustStock(existing.getProduct(), revertDelta, null, false);

        existing.setActiveFlag(0);
        existing.setUpdateDate(Instant.now());
        invoiceDAO.update(existing);
        historyService.Save(existing, constant.ACTION_DELETE);
    }

    @Transactional(readOnly = true)
    public List<Invoice> FindByProperties(String code) {
        return invoiceDAO.findByProperty("code", code);
    }

    @Transactional(readOnly = true)
    public List<Invoice> FindAllProduct(Invoice invoice, paging paging) {
        StringBuilder query = new StringBuilder();
        Map<String, Object> params = new HashMap<>();

        if (invoice != null) {
            if (invoice.getType() != null && invoice.getType() != 0) {
                query.append(" and model.type = :type");
                params.put("type", invoice.getType());
            }
            if (invoice.getCode() != null && !invoice.getCode().isBlank()) {
                query.append(" and model.code like :code");
                params.put("code", "%" + invoice.getCode().trim() + "%");
            }
            // Chuyển Date -> Instant khớp với kiểu cột updateDate của Invoice
            if (invoice.getFromdate() != null) {
                query.append(" and model.updateDate >= :fromdate");
                params.put("fromdate", invoice.getFromdate().toInstant());
            }
            if (invoice.getTodate() != null) {
                Instant endOfDay = invoice.getTodate().toInstant().plus(1, ChronoUnit.DAYS).minusNanos(1);
                query.append(" and model.updateDate <= :todate");
                params.put("todate", endOfDay);
            }
        }
        query.append(" order by model.updateDate desc");
        return invoiceDAO.findAll(query.toString(), params, paging);
    }

    @Transactional(readOnly = true)
    public Invoice FindByIdProduct(int id) {
        Invoice inv = invoiceDAO.findById(Invoice.class, id);
        return (inv != null && Integer.valueOf(1).equals(inv.getActiveFlag())) ? inv : null;
    }

    private void validateQuantityAndPrice(Invoice invoice) {
        if (invoice == null) {
            throw new IllegalArgumentException("Thông tin phiếu không hợp lệ.");
        }
        if (invoice.getQty() == null || invoice.getQty() <= 0) {
            throw new IllegalArgumentException("Số lượng phiếu nhập/xuất phải lớn hơn 0.");
        }
        if (invoice.getPrice() == null || invoice.getPrice().signum() < 0) {
            throw new IllegalArgumentException("Đơn giá phiếu nhập/xuất không được âm.");
        }
    }

    private ProductInfo resolveProduct(Invoice invoice) {
        if (invoice.getProduct() == null || invoice.getProduct().getId() == null) {
            throw new IllegalArgumentException("Vui lòng chọn sản phẩm.");
        }
        ProductInfo managed = productInfoDAO.findById(ProductInfo.class, invoice.getProduct().getId());
        if (managed == null || !Integer.valueOf(1).equals(managed.getActiveFlag())) {
            throw new IllegalArgumentException("Sản phẩm không tồn tại hoặc đã bị xóa.");
        }
        return managed;
    }

    private Supplier resolveSupplier(Invoice invoice) {
        if (invoice.getSupplier() == null || invoice.getSupplier().getId() == null) {
            return null;
        }
        Supplier managed = supplierDAO.findById(Supplier.class, invoice.getSupplier().getId());
        if (managed == null || !Integer.valueOf(1).equals(managed.getActiveFlag())) {
            return null;
        }
        return managed;
    }
}
