package inventory.model;

import java.io.Serializable;
import java.math.BigDecimal;

public class ShopCartItem implements Serializable {
    private static final long serialVersionUID = 1L;

    private Integer productId;
    private String productCode;
    private String productName;
    private String imgUrl;
    private BigDecimal unitPrice = BigDecimal.ZERO;
    private int qty;
    private int availableStock;
    private int warrantyMonths = 12;
    private String selectedStorage = "";
    private String selectedColor = "";
    private BigDecimal variantPriceDelta = BigDecimal.ZERO;
    private boolean flashClaimed = false;
    private long flashHoldExpiresAtEpochMs = 0L;
    private String flashHoldToken = "";
    private java.util.List<String> flashHoldTokens = new java.util.ArrayList<>();

    public ShopCartItem() {
    }

    public ShopCartItem(Integer productId, String productCode, String productName, String imgUrl,
                        BigDecimal unitPrice, int qty, int availableStock, int warrantyMonths) {
        this.productId = productId;
        this.productCode = productCode;
        this.productName = productName;
        this.imgUrl = imgUrl;
        this.unitPrice = unitPrice != null ? unitPrice : BigDecimal.ZERO;
        this.qty = qty;
        this.availableStock = availableStock;
        this.warrantyMonths = warrantyMonths > 0 ? warrantyMonths : 12;
    }

    public BigDecimal getLineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(Math.max(0, qty)));
    }

    public String getVariantLabel() {
        String s = selectedStorage != null ? selectedStorage.trim() : "";
        String c = selectedColor != null ? selectedColor.trim() : "";
        if (!s.isEmpty() && !c.isEmpty()) return s + " · " + c;
        if (!s.isEmpty()) return s;
        return c;
    }

    public boolean hasVariant() {
        return !getVariantLabel().isEmpty();
    }

    public Integer getProductId() { return productId; }
    public void setProductId(Integer productId) { this.productId = productId; }

    public String getProductCode() { return productCode; }
    public void setProductCode(String productCode) { this.productCode = productCode; }

    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    public String getImgUrl() { return imgUrl; }
    public void setImgUrl(String imgUrl) { this.imgUrl = imgUrl; }

    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice != null ? unitPrice : BigDecimal.ZERO; }

    public int getQty() { return qty; }
    public void setQty(int qty) { this.qty = qty; }

    public int getAvailableStock() { return availableStock; }
    public void setAvailableStock(int availableStock) { this.availableStock = availableStock; }

    public int getWarrantyMonths() { return warrantyMonths; }
    public void setWarrantyMonths(int warrantyMonths) { this.warrantyMonths = warrantyMonths; }

    public String getSelectedStorage() { return selectedStorage; }
    public void setSelectedStorage(String selectedStorage) { this.selectedStorage = selectedStorage != null ? selectedStorage.trim() : ""; }

    public String getSelectedColor() { return selectedColor; }
    public void setSelectedColor(String selectedColor) { this.selectedColor = selectedColor != null ? selectedColor.trim() : ""; }

    public BigDecimal getVariantPriceDelta() { return variantPriceDelta != null ? variantPriceDelta : BigDecimal.ZERO; }
    public void setVariantPriceDelta(BigDecimal variantPriceDelta) {
        this.variantPriceDelta = variantPriceDelta != null ? variantPriceDelta : BigDecimal.ZERO;
    }

    public boolean isFlashClaimed() { return flashClaimed; }
    public void setFlashClaimed(boolean flashClaimed) { this.flashClaimed = flashClaimed; }

    public long getFlashHoldExpiresAtEpochMs() { return flashHoldExpiresAtEpochMs; }
    public void setFlashHoldExpiresAtEpochMs(long flashHoldExpiresAtEpochMs) {
        this.flashHoldExpiresAtEpochMs = Math.max(0L, flashHoldExpiresAtEpochMs);
    }

    public String getFlashHoldToken() { return flashHoldToken != null ? flashHoldToken : ""; }
    public void setFlashHoldToken(String flashHoldToken) {
        this.flashHoldToken = flashHoldToken != null ? flashHoldToken : "";
    }

    public java.util.List<String> getFlashHoldTokens() {
        if (flashHoldTokens == null) {
            flashHoldTokens = new java.util.ArrayList<>();
        }
        if (flashHoldTokens.isEmpty() && flashHoldToken != null && !flashHoldToken.isBlank()) {
            flashHoldTokens.add(flashHoldToken);
        }
        return flashHoldTokens;
    }

    public void addFlashHoldToken(String token) {
        if (token == null || token.isBlank()) return;
        if (flashHoldTokens == null) {
            flashHoldTokens = new java.util.ArrayList<>();
        }
        if (!flashHoldTokens.contains(token)) {
            flashHoldTokens.add(token);
        }
        this.flashHoldToken = token;
    }

    public void clearFlashHold() {
        this.flashClaimed = false;
        this.flashHoldExpiresAtEpochMs = 0L;
        this.flashHoldToken = "";
        if (this.flashHoldTokens != null) {
            this.flashHoldTokens.clear();
        }
    }

    public boolean isFlashHoldActive() {
        return flashClaimed && flashHoldExpiresAtEpochMs > System.currentTimeMillis();
    }

    public long getFlashHoldRemainingSeconds() {
        if (!isFlashHoldActive()) return 0L;
        return Math.max(0L, (flashHoldExpiresAtEpochMs - System.currentTimeMillis()) / 1000L);
    }
}
