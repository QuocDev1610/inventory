package inventory.dao.entity;

import javax.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "product_info")
public class ProductInfo {
    @Transient
    private MultipartFile multipartFile;
    @Transient
    private MultipartFile[] galleryFiles;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cate_id", nullable = false)
    private Category cate;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Lob
    @Column(name = "description")
    private String description;

    @Column(name = "img_url", nullable = false, length = 200)
    private String imgUrl;

    @Lob
    @Column(name = "gallery_urls")
    private String galleryUrls;

    @Column(name = "min_stock")
    private Integer minStock;

    @Column(name = "sell_price", precision = 15, scale = 2)
    private BigDecimal sellPrice;

    @Column(name = "warranty_months")
    private Integer warrantyMonths;

    @Column(name = "flash_sale_active")
    private Integer flashSaleActive;

    @Column(name = "flash_sale_price", precision = 15, scale = 2)
    private BigDecimal flashSalePrice;

    @Column(name = "flash_sale_qty")
    private Integer flashSaleQty;

    @Column(name = "flash_sale_sold")
    private Integer flashSaleSold;

    @Column(name = "flash_sale_start")
    private Instant flashSaleStart;

    @Column(name = "flash_sale_end")
    private Instant flashSaleEnd;

    @ColumnDefault("1")
    @Column(name = "active_flag", nullable = false)
    private Integer activeFlag;

    @ColumnDefault("CURRENT_TIMESTAMP(6)")
    @Column(name = "CREATE_DATE", nullable = false)
    private Instant createDate;

    @ColumnDefault("CURRENT_TIMESTAMP(6)")
    @Column(name = "UPDATE_DATE", nullable = false)
    private Instant updateDate;

    @OneToMany(mappedBy = "product")
    private Set<History> histories = new LinkedHashSet<>();

    @OneToMany
    @JoinColumn(name = "product_id")
    private Set<Invoice> invoices = new LinkedHashSet<>();

    @OneToMany(mappedBy = "product")
    private Set<ProductInStock> productInStocks = new LinkedHashSet<>();

    public Set<ProductInStock> getProductInStocks() {
        return productInStocks;
    }

    public void setProductInStocks(Set<ProductInStock> productInStocks) {
        this.productInStocks = productInStocks;
    }

    public Set<Invoice> getInvoices() {
        return invoices;
    }

    public void setInvoices(Set<Invoice> invoices) {
        this.invoices = invoices;
    }

    public Set<History> getHistories() {
        return histories;
    }

    public void setHistories(Set<History> histories) {
        this.histories = histories;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Category getCate() {
        return cate;
    }

    public void setCate(Category cate) {
        this.cate = cate;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getImgUrl() {
        return imgUrl;
    }

    public void setImgUrl(String imgUrl) {
        this.imgUrl = imgUrl;
    }

    public Integer getActiveFlag() {
        return activeFlag;
    }

    public void setActiveFlag(Integer activeFlag) {
        this.activeFlag = activeFlag;
    }

    public Instant getCreateDate() {
        return createDate;
    }

    public void setCreateDate(Instant createDate) {
        this.createDate = createDate;
    }

    public Instant getUpdateDate() {
        return updateDate;
    }

    public void setUpdateDate(Instant updateDate) {
        this.updateDate = updateDate;
    }

    public MultipartFile getMultipartFile() {
        return multipartFile;
    }

    public void setMultipartFile(MultipartFile multipartFile) {
        this.multipartFile = multipartFile;
    }

    public Integer getMinStock() {
        return minStock;
    }

    public void setMinStock(Integer minStock) {
        this.minStock = minStock;
    }

    @Transient
    public int getEffectiveMinStock() {
        return (minStock != null && minStock >= 0) ? minStock : 10;
    }

    public BigDecimal getSellPrice() {
        return sellPrice;
    }

    public void setSellPrice(BigDecimal sellPrice) {
        this.sellPrice = sellPrice;
    }

    public Integer getWarrantyMonths() {
        return warrantyMonths;
    }

    public void setWarrantyMonths(Integer warrantyMonths) {
        this.warrantyMonths = warrantyMonths;
    }

    public Integer getFlashSaleActive() { return flashSaleActive; }
    public void setFlashSaleActive(Integer flashSaleActive) { this.flashSaleActive = flashSaleActive; }

    public BigDecimal getFlashSalePrice() { return flashSalePrice; }
    public void setFlashSalePrice(BigDecimal flashSalePrice) { this.flashSalePrice = flashSalePrice; }

    public Integer getFlashSaleQty() { return flashSaleQty; }
    public void setFlashSaleQty(Integer flashSaleQty) { this.flashSaleQty = flashSaleQty; }

    public Integer getFlashSaleSold() { return flashSaleSold; }
    public void setFlashSaleSold(Integer flashSaleSold) { this.flashSaleSold = flashSaleSold; }

    public Instant getFlashSaleStart() { return flashSaleStart; }
    public void setFlashSaleStart(Instant flashSaleStart) { this.flashSaleStart = flashSaleStart; }

    public Instant getFlashSaleEnd() { return flashSaleEnd; }
    public void setFlashSaleEnd(Instant flashSaleEnd) { this.flashSaleEnd = flashSaleEnd; }

    @Transient
    public boolean isFlashSaleConfigured() {
        return Integer.valueOf(1).equals(flashSaleActive)
                && flashSaleQty != null && flashSaleQty > 0;
    }

    @Transient
    public boolean isFlashSaleWithinWindow(Instant now) {
        Instant t = (now != null) ? now : Instant.now();
        if (flashSaleStart != null && t.isBefore(flashSaleStart)) {
            return false;
        }
        if (flashSaleEnd != null && !t.isBefore(flashSaleEnd)) {
            return false;
        }
        return true;
    }

    @Transient
    public boolean isFlashSaleEnabled() {
        return isFlashSaleConfigured() && isFlashSaleWithinWindow(Instant.now());
    }

    @Transient
    public String getFlashSaleScheduleStatus() {
        if (!isFlashSaleConfigured()) return "OFF";
        Instant now = Instant.now();
        if (flashSaleStart != null && now.isBefore(flashSaleStart)) return "UPCOMING";
        if (flashSaleEnd != null && !now.isBefore(flashSaleEnd)) return "ENDED";
        if (isFlashSaleSoldOut()) return "SOLD_OUT";
        return "ACTIVE";
    }

    @Transient
    public String getFlashSaleStartInput() {
        if (flashSaleStart == null) return "";
        return LocalDateTime.ofInstant(flashSaleStart, ZoneId.of("Asia/Ho_Chi_Minh"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
    }

    @Transient
    public String getFlashSaleEndInput() {
        if (flashSaleEnd == null) return "";
        return LocalDateTime.ofInstant(flashSaleEnd, ZoneId.of("Asia/Ho_Chi_Minh"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
    }

    @Transient
    public String getFlashSaleWindowLabel() {
        if (flashSaleStart == null && flashSaleEnd == null) {
            return "Chạy liên tục (hết ngày)";
        }
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm");
        ZoneId vn = ZoneId.of("Asia/Ho_Chi_Minh");
        String s = flashSaleStart != null ? LocalDateTime.ofInstant(flashSaleStart, vn).format(fmt) : "Ngay lập tức";
        String e = flashSaleEnd != null ? LocalDateTime.ofInstant(flashSaleEnd, vn).format(fmt) : "Không giới hạn";
        return s + " → " + e;
    }

    @Transient
    public int getEffectiveFlashSaleQty() {
        return flashSaleQty != null && flashSaleQty > 0 ? flashSaleQty : 0;
    }

    @Transient
    public int getEffectiveFlashSaleSold() {
        return flashSaleSold != null && flashSaleSold > 0 ? flashSaleSold : 0;
    }

    @Transient
    public int getFlashSaleRemaining() {
        if (!isFlashSaleEnabled()) return 0;
        return Math.max(0, getEffectiveFlashSaleQty() - getEffectiveFlashSaleSold());
    }

    @Transient
    public boolean isFlashSaleSoldOut() {
        return isFlashSaleEnabled() && getFlashSaleRemaining() <= 0;
    }

    @Transient
    public int getFlashSaleSoldPercent() {
        int total = getEffectiveFlashSaleQty();
        if (total <= 0) return 0;
        int sold = Math.min(total, getEffectiveFlashSaleSold());
        return (int) Math.round(sold * 100.0 / total);
    }

    @Transient
    public BigDecimal resolveEffectiveFlashPrice(BigDecimal baseSellPrice) {
        BigDecimal base = baseSellPrice != null ? baseSellPrice : BigDecimal.ZERO;
        if (isFlashSaleEnabled() && !isFlashSaleSoldOut()
                && flashSalePrice != null
                && flashSalePrice.compareTo(BigDecimal.ZERO) > 0
                && (base.compareTo(BigDecimal.ZERO) <= 0 || flashSalePrice.compareTo(base) < 0)) {
            return flashSalePrice;
        }
        return base;
    }

    public String getGalleryUrls() {
        return galleryUrls;
    }

    public void setGalleryUrls(String galleryUrls) {
        this.galleryUrls = galleryUrls;
    }

    public MultipartFile[] getGalleryFiles() {
        return galleryFiles;
    }

    public void setGalleryFiles(MultipartFile[] galleryFiles) {
        this.galleryFiles = galleryFiles;
    }

    @Transient
    public List<String> getGalleryImageList() {
        List<String> list = new ArrayList<>();
        if (galleryUrls == null || galleryUrls.isBlank()) {
            return list;
        }
        String[] parts = galleryUrls.split("[\\r\\n,|]+");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty() && !list.contains(trimmed)) {
                list.add(trimmed);
            }
        }
        return list;
    }

    @Transient
    public List<String> getAllImages() {
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        if (imgUrl != null && !imgUrl.isBlank()) {
            ordered.add(imgUrl.trim());
        }
        ordered.addAll(getGalleryImageList());
        return new ArrayList<>(ordered);
    }

    @Transient
    public String getSecondaryImgUrl() {
        List<String> all = getAllImages();
        return all.size() > 1 ? all.get(1) : "";
    }

    @Transient
    public String getAllImagesJoined() {
        return String.join("|", getAllImages());
    }

    @Transient
    public String getShortSummary() {
        if (description == null || description.isBlank()) {
            return "";
        }
        for (String line : description.split("\\r?\\n")) {
            String t = line.trim();
            if (!t.isEmpty() && !t.startsWith("-") && !t.startsWith("•")) {
                return t;
            }
        }
        return description.trim();
    }

    @Transient
    public List<String[]> getSpecEntries() {
        List<String[]> rows = new ArrayList<>();
        if (description == null || description.isBlank()) {
            return rows;
        }
        for (String raw : description.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.startsWith("-") || line.startsWith("•")) {
                String body = line.substring(1).trim();
                int colon = body.indexOf(':');
                if (colon > 0 && colon < body.length() - 1) {
                    rows.add(new String[]{body.substring(0, colon).trim(), body.substring(colon + 1).trim()});
                }
            }
        }
        return rows;
    }

    @Transient
    public List<String> getDescriptionParagraphs() {
        List<String> paras = new ArrayList<>();
        if (description == null || description.isBlank()) {
            return paras;
        }
        for (String raw : description.split("\\r?\\n")) {
            String line = raw.trim();
            if (!line.isEmpty() && !line.startsWith("-") && !line.startsWith("•")) {
                paras.add(line);
            }
        }
        return paras;
    }

    @Transient
    public int getEffectiveWarrantyMonths() {
        return (warrantyMonths != null && warrantyMonths > 0) ? warrantyMonths : 12;
    }

    @Transient
    public BigDecimal resolveSellPrice(BigDecimal costPriceFallback) {
        if (sellPrice != null && sellPrice.compareTo(BigDecimal.ZERO) > 0) {
            return sellPrice;
        }
        if (costPriceFallback != null && costPriceFallback.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal markup = costPriceFallback.multiply(new BigDecimal("1.18"));
            BigDecimal tenThousand = new BigDecimal("10000");
            return markup.divide(tenThousand, 0, RoundingMode.CEILING).multiply(tenThousand);
        }
        return BigDecimal.ZERO;
    }
}