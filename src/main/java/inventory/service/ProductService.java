package inventory.service;

import inventory.dao.CategoryDAO;
import inventory.dao.ProductinStockDAO;
import inventory.dao.entity.Category;
import inventory.dao.entity.ProductInStock;
import inventory.dao.entity.ProductInfo;
import inventory.dao.productInfoDA0;
import inventory.model.paging;
import org.apache.commons.io.FilenameUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.*;

@Service
@Transactional
public class ProductService {
    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");

    private final CategoryDAO categoryDAO;
    private final productInfoDA0 productInfoDAO;
    private ProductinStockDAO productInStockDAO;
    private ShopCatalogService catalogService;

    @Value("${app.upload.dir:D:/upload}")
    private String uploadDir;

    public ProductService(CategoryDAO categoryDAO, productInfoDA0 productInfoDAO) {
        this.categoryDAO = categoryDAO;
        this.productInfoDAO = productInfoDAO;
    }

    @Autowired(required = false)
    public void setProductInStockDAO(ProductinStockDAO productInStockDAO) {
        this.productInStockDAO = productInStockDAO;
    }

    @Autowired(required = false)
    public void setCatalogService(ShopCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    private void evictCatalogCache() {
        if (catalogService != null) {
            catalogService.evictCache();
        }
    }

    // ==================== CATEGORY ====================

    public void save(Category category) {
        Instant now = Instant.now();
        category.setActiveFlag(1);
        category.setCreateDate(now);
        category.setUpdateDate(now);
        categoryDAO.save(category);
        evictCatalogCache();
    }

    public void Update(Category category) {
        Category existing = FindById(category.getId());
        if (existing == null) {
            throw new IllegalArgumentException("Danh mục không tồn tại.");
        }
        existing.setCode(category.getCode());
        existing.setName(category.getName());
        existing.setDescription(category.getDescription());
        existing.setUpdateDate(Instant.now());
        categoryDAO.update(existing);
        evictCatalogCache();
    }

    public void delete(Category category) {
        Category existing = FindById(category.getId());
        if (existing == null) return;
        List<ProductInfo> activeProducts = productInfoDAO.findByProperty("cate.id", existing.getId());
        if (activeProducts != null && !activeProducts.isEmpty()) {
            throw new IllegalStateException("Không thể xóa danh mục '" + existing.getName()
                    + "' vì đang có " + activeProducts.size() + " sản phẩm hoạt động. Hãy chuyển danh mục hoặc xóa sản phẩm trước.");
        }
        existing.setActiveFlag(0);
        existing.setUpdateDate(Instant.now());
        categoryDAO.update(existing);
        evictCatalogCache();
    }

    @Transactional(readOnly = true)
    public List<Category> FindByCode(String code) {
        return categoryDAO.findByProperty("code", code);
    }

    @Transactional(readOnly = true)
    public List<Category> FindAll(Category category, paging paging) {
        StringBuilder query = new StringBuilder();
        Map<String, Object> params = new HashMap<>();
        if (category != null) {
            if (category.getId() != null && category.getId() != 0) {
                query.append(" and model.id = :id");
                params.put("id", category.getId());
            }
            if (category.getCode() != null && !category.getCode().isBlank()) {
                query.append(" and model.code like :code");
                params.put("code", "%" + category.getCode().trim() + "%");
            }
            if (category.getName() != null && !category.getName().isBlank()) {
                query.append(" and model.name like :name");
                params.put("name", "%" + category.getName().trim() + "%");
            }
            if (category.getDescription() != null && !category.getDescription().isBlank()) {
                query.append(" and model.description like :description");
                params.put("description", "%" + category.getDescription().trim() + "%");
            }
        }
        return categoryDAO.findAll(query.toString(), params, paging);
    }

    @Transactional(readOnly = true)
    public Category FindById(int id) {
        Category c = categoryDAO.findById(Category.class, id);
        return (c != null && Integer.valueOf(1).equals(c.getActiveFlag())) ? c : null;
    }

    // ==================== PRODUCT ====================

    public void saveProductInfo(ProductInfo productInfo) throws IOException {
        if (productInfo.getCate() != null && productInfo.getCate().getId() != null) {
            Category cate = FindById(productInfo.getCate().getId());
            if (cate == null) throw new IllegalArgumentException("Danh mục không hợp lệ.");
            productInfo.setCate(cate);
        }

        if (productInfo.getMultipartFile() != null && !productInfo.getMultipartFile().isEmpty()) {
            String safeFilename = saveUploadedImage(productInfo.getMultipartFile());
            productInfo.setImgUrl("/upload/" + safeFilename);
        } else {
            productInfo.setImgUrl("");
        }
        productInfo.setGalleryUrls(mergeGalleryUrls(productInfo.getGalleryUrls(), productInfo.getGalleryFiles()));

        Instant now = Instant.now();
        if (productInfo.getMinStock() == null || productInfo.getMinStock() < 0) { productInfo.setMinStock(10); }
        if (productInfo.getWarrantyMonths() == null || productInfo.getWarrantyMonths() < 0) { productInfo.setWarrantyMonths(12); }
        if (productInfo.getSellPrice() != null && productInfo.getSellPrice().signum() < 0) {
            throw new IllegalArgumentException("Giá bán niêm yết không được âm.");
        }
        productInfo.setActiveFlag(1);
        productInfo.setCreateDate(now);
        productInfo.setUpdateDate(now);
        productInfoDAO.save(productInfo);
        evictCatalogCache();
        log.info("Inserted product code={}", productInfo.getCode());
    }

    public void Update(ProductInfo formProduct) throws IOException {
        ProductInfo existing = FindByIdProduct(formProduct.getId());
        if (existing == null) {
            throw new IllegalArgumentException("Sản phẩm không tồn tại.");
        }

        existing.setCode(formProduct.getCode());
        existing.setName(formProduct.getName());
        existing.setDescription(formProduct.getDescription());
        if (formProduct.getMinStock() != null && formProduct.getMinStock() >= 0) {
            existing.setMinStock(formProduct.getMinStock());
        } else if (existing.getMinStock() == null) {
            existing.setMinStock(10);
        }
        if (formProduct.getSellPrice() != null) {
            if (formProduct.getSellPrice().signum() < 0) {
                throw new IllegalArgumentException("Giá bán niêm yết không được âm.");
            }
            existing.setSellPrice(formProduct.getSellPrice());
        }
        if (formProduct.getWarrantyMonths() != null && formProduct.getWarrantyMonths() >= 0) {
            existing.setWarrantyMonths(formProduct.getWarrantyMonths());
        } else if (existing.getWarrantyMonths() == null) {
            existing.setWarrantyMonths(12);
        }

        if (formProduct.getCate() != null && formProduct.getCate().getId() != null) {
            Category cate = FindById(formProduct.getCate().getId());
            if (cate == null) throw new IllegalArgumentException("Danh mục không hợp lệ.");
            existing.setCate(cate);
        }

        // Chỉ đổi ảnh nếu người dùng thực sự tải lên ảnh mới; nếu không -> GIỮ NGUYÊN ảnh cũ!
        if (formProduct.getMultipartFile() != null && !formProduct.getMultipartFile().isEmpty()) {
            String safeFilename = saveUploadedImage(formProduct.getMultipartFile());
            existing.setImgUrl("/upload/" + safeFilename);
        }
        String baseGallery = formProduct.getGalleryUrls() != null ? formProduct.getGalleryUrls() : existing.getGalleryUrls();
        existing.setGalleryUrls(mergeGalleryUrls(baseGallery, formProduct.getGalleryFiles()));

        existing.setUpdateDate(Instant.now());
        productInfoDAO.update(existing);
        evictCatalogCache();
        log.info("Updated product id={}", existing.getId());
    }

    public void delete(ProductInfo productInfo) {
        ProductInfo existing = FindByIdProduct(productInfo.getId());
        if (existing == null) return;
        if (productInStockDAO != null) {
            List<ProductInStock> stockList = productInStockDAO.findByProperty("product.id", existing.getId());
            if (stockList != null && !stockList.isEmpty()) {
                int qty = stockList.get(0).getQty() != null ? stockList.get(0).getQty() : 0;
                if (qty > 0) {
                    throw new IllegalStateException("Không thể xóa sản phẩm '" + existing.getName()
                            + "' khi kho vẫn còn " + qty + " chiếc tồn. Hãy xuất kho hoặc kiểm kê về 0 trước.");
                }
            }
        }
        existing.setFlashSaleActive(0);
        existing.setActiveFlag(0);
        existing.setUpdateDate(Instant.now());
        productInfoDAO.update(existing);
        evictCatalogCache();
    }

    @Transactional(readOnly = true)
    public List<ProductInfo> FindByCodeProduct(String code) {
        return productInfoDAO.findByProperty("code", code);
    }

    @Transactional(readOnly = true)
    public List<ProductInfo> FindAllProduct(ProductInfo productInfo, paging paging) {
        StringBuilder query = new StringBuilder();
        Map<String, Object> params = new HashMap<>();
        if (productInfo != null) {
            if (productInfo.getId() != null && productInfo.getId() != 0) {
                query.append(" and model.id = :id");
                params.put("id", productInfo.getId());
            }
            if (productInfo.getCode() != null && !productInfo.getCode().isBlank()) {
                query.append(" and model.code like :code");
                params.put("code", "%" + productInfo.getCode().trim() + "%");
            }
            if (productInfo.getName() != null && !productInfo.getName().isBlank()) {
                query.append(" and model.name like :name");
                params.put("name", "%" + productInfo.getName().trim() + "%");
            }
            if (productInfo.getDescription() != null && !productInfo.getDescription().isBlank()) {
                query.append(" and model.description like :description");
                params.put("description", "%" + productInfo.getDescription().trim() + "%");
            }
        }
        return productInfoDAO.findAll(query.toString(), params, paging);
    }

    @Transactional(readOnly = true)
    public ProductInfo FindByIdProduct(int id) {
        ProductInfo p = productInfoDAO.findById(ProductInfo.class, id);
        return (p != null && Integer.valueOf(1).equals(p.getActiveFlag())) ? p : null;
    }

    private String saveUploadedImage(MultipartFile file) throws IOException {
        String original = file.getOriginalFilename();
        String ext = (original != null)
                ? FilenameUtils.getExtension(original).toLowerCase(Locale.ROOT)
                : "";
        String contentType = file.getContentType();

        if (!ALLOWED_EXTENSIONS.contains(ext) || contentType == null || !ALLOWED_MIME_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Chỉ chấp nhận ảnh JPG, JPEG, PNG, GIF, WEBP.");
        }

        // Tạo tên file ngẫu nhiên bằng UUID -> triệt tiêu hoàn toàn Path Traversal (../../) & trùng tên
        String safeFilename = UUID.randomUUID() + "." + ext;
        Path rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(rootDir);

        Path targetPath = rootDir.resolve(safeFilename).normalize();
        if (!targetPath.startsWith(rootDir)) {
            throw new SecurityException("Đường dẫn tệp không hợp lệ.");
        }

        file.transferTo(targetPath.toFile());
        return safeFilename;
    }

    private String mergeGalleryUrls(String existingRaw, MultipartFile[] extraFiles) throws IOException {
        LinkedHashSet<String> urls = new LinkedHashSet<>();
        if (existingRaw != null && !existingRaw.isBlank()) {
            for (String part : existingRaw.split("[\\r\\n,|]+")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    urls.add(trimmed);
                }
            }
        }
        if (extraFiles != null) {
            for (MultipartFile f : extraFiles) {
                if (f != null && !f.isEmpty()) {
                    String safe = saveUploadedImage(f);
                    urls.add("/upload/" + safe);
                }
            }
        }
        return urls.isEmpty() ? null : String.join("\n", urls);
    }
}
