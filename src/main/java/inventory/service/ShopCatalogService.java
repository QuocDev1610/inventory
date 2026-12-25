package inventory.service;

import inventory.dao.CategoryDAO;
import inventory.dao.ProductinStockDAO;
import inventory.dao.entity.Category;
import inventory.dao.entity.ProductInStock;
import inventory.dao.entity.ProductInfo;
import inventory.dao.productInfoDA0;
import inventory.model.ShopProductView;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class ShopCatalogService {
    private final productInfoDA0 productInfoDAO;
    private final ProductinStockDAO productInStockDAO;
    private final CategoryDAO categoryDAO;
    private final ReviewService reviewService;
    private final TransactionTemplate transactionTemplate;
    private final Object catalogLoadLock = new Object();
    private final Object categoryLoadLock = new Object();

    @Value("${app.catalog.cache-ttl-ms:0}")
    private long catalogCacheTtlMs = 0L;

    private volatile List<Category> cachedCategories;
    private volatile long cachedCategoriesAtMs;
    private volatile List<ShopProductView> cachedBaseCatalog;
    private volatile long cachedBaseCatalogAtMs;

    @Autowired
    public ShopCatalogService(productInfoDA0 productInfoDAO,
                              ProductinStockDAO productInStockDAO,
                              CategoryDAO categoryDAO,
                              ReviewService reviewService,
                              PlatformTransactionManager transactionManager) {
        this.productInfoDAO = productInfoDAO;
        this.productInStockDAO = productInStockDAO;
        this.categoryDAO = categoryDAO;
        this.reviewService = reviewService;
        this.transactionTemplate = (transactionManager != null) ? new TransactionTemplate(transactionManager) : null;
    }

    public ShopCatalogService(productInfoDA0 productInfoDAO,
                              ProductinStockDAO productInStockDAO,
                              CategoryDAO categoryDAO,
                              ReviewService reviewService) {
        this(productInfoDAO, productInStockDAO, categoryDAO, reviewService, null);
    }

    private <T> T runInTransaction(java.util.function.Supplier<T> supplier) {
        if (transactionTemplate != null) {
            return transactionTemplate.execute(status -> supplier.get());
        }
        return supplier.get();
    }

    public void evictCache() {
        cachedBaseCatalog = null;
        cachedBaseCatalogAtMs = 0L;
        cachedCategories = null;
        cachedCategoriesAtMs = 0L;
    }

    public List<Category> findAllCategories() {
        long now = System.currentTimeMillis();
        if (catalogCacheTtlMs > 0) {
            List<Category> snap = cachedCategories;
            if (snap != null && (now - cachedCategoriesAtMs) < catalogCacheTtlMs) {
                return snap;
            }
            synchronized (categoryLoadLock) {
                now = System.currentTimeMillis();
                snap = cachedCategories;
                if (snap != null && (now - cachedCategoriesAtMs) < catalogCacheTtlMs) {
                    return snap;
                }
                List<Category> loaded = loadCategoriesFromDb();
                cachedCategories = loaded;
                cachedCategoriesAtMs = System.currentTimeMillis();
                return loaded;
            }
        }
        return loadCategoriesFromDb();
    }

    private List<Category> loadCategoriesFromDb() {
        return runInTransaction(() -> {
            List<Category> list = categoryDAO.findAll(" order by model.name asc", null, null);
            return (list != null) ? Collections.unmodifiableList(new ArrayList<>(list)) : List.of();
        });
    }

    private List<ShopProductView> getBaseCatalogViews() {
        long now = System.currentTimeMillis();
        if (catalogCacheTtlMs > 0) {
            List<ShopProductView> snap = cachedBaseCatalog;
            if (snap != null && (now - cachedBaseCatalogAtMs) < catalogCacheTtlMs) {
                return snap;
            }
            synchronized (catalogLoadLock) {
                now = System.currentTimeMillis();
                snap = cachedBaseCatalog;
                if (snap != null && (now - cachedBaseCatalogAtMs) < catalogCacheTtlMs) {
                    return snap;
                }
                List<ShopProductView> loaded = loadBaseCatalogFromDb();
                cachedBaseCatalog = loaded;
                cachedBaseCatalogAtMs = System.currentTimeMillis();
                return loaded;
            }
        }
        return loadBaseCatalogFromDb();
    }

    private List<ShopProductView> loadBaseCatalogFromDb() {
        return runInTransaction(() -> {
            List<ProductInfo> products = productInfoDAO.findAll(" order by model.id asc", null, null);
            if (products == null || products.isEmpty()) {
                return List.of();
            }

            Map<Integer, ProductInStock> stockMap = buildStockMap();
            Map<Integer, ReviewService.RatingSummary> ratingMap = reviewService.getAllProductRatingSummaries();
            List<Category> cats = categoryDAO.findAll(" order by model.name asc", null, null);
            Map<Integer, String> categoryNameMap = new HashMap<>();
            if (cats != null) {
                for (Category c : cats) {
                    if (c != null && c.getId() != null && c.getName() != null) {
                        categoryNameMap.put(c.getId(), c.getName());
                    }
                }
                if (catalogCacheTtlMs > 0) {
                    cachedCategories = Collections.unmodifiableList(new ArrayList<>(cats));
                    cachedCategoriesAtMs = System.currentTimeMillis();
                }
            }

            List<ShopProductView> baseViews = new ArrayList<>(products.size());
            for (ProductInfo p : products) {
                Integer catId = (p.getCate() != null) ? p.getCate().getId() : null;
                String catName = (catId != null && categoryNameMap.containsKey(catId))
                        ? categoryNameMap.get(catId)
                        : ((p.getCate() != null && p.getCate().getName() != null) ? p.getCate().getName() : "Khác");

                ProductInStock stock = stockMap.get(p.getId());
                int qty = (stock != null && stock.getQty() != null) ? Math.max(0, stock.getQty()) : 0;
                BigDecimal costFallback = (stock != null) ? stock.getPrice() : BigDecimal.ZERO;
                BigDecimal sellPrice = p.resolveSellPrice(costFallback);
                ReviewService.RatingSummary rs = ratingMap.get(p.getId());

                baseViews.add(new ShopProductView(
                        p,
                        catName,
                        catId,
                        sellPrice,
                        qty,
                        p.getEffectiveWarrantyMonths(),
                        rs != null ? rs.getAverage() : 0.0,
                        rs != null ? rs.getCount() : 0
                ));
            }

            return Collections.unmodifiableList(baseViews);
        });
    }

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static String normalizeSearch(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace('đ', 'd');
        String folded = DIACRITICS.matcher(Normalizer.normalize(lower, Normalizer.Form.NFD)).replaceAll("");
        return WHITESPACE.matcher(folded.trim()).replaceAll(" ");
    }

    public List<ShopProductView> browseProducts(String keyword, Integer categoryId, String sort) {
        return browseProducts(keyword, categoryId, sort, "", false);
    }

    public List<ShopProductView> browseProducts(String keyword,
                                                Integer categoryId,
                                                String sort,
                                                String priceRange,
                                                boolean inStockOnly) {
        List<ShopProductView> baseViews = getBaseCatalogViews();
        if (baseViews.isEmpty()) {
            return List.of();
        }

        String kw = (keyword != null) ? normalizeSearch(keyword) : "";
        String pr = (priceRange != null) ? priceRange.trim().toLowerCase(Locale.ROOT) : "";
        List<ShopProductView> views = new ArrayList<>(baseViews.size());
        Set<Integer> directMatches = new HashSet<>();

        for (ShopProductView v : baseViews) {
            ProductInfo p = v.getProduct();
            Integer catId = v.getCategoryId();
            String catName = v.getCategoryName() != null ? v.getCategoryName() : "Khác";

            if (categoryId != null && categoryId > 0 && !categoryId.equals(catId)) {
                continue;
            }
            if (!kw.isEmpty()) {
                String nameAndCode = normalizeSearch(Objects.toString(p.getName(), "") + " "
                        + Objects.toString(p.getCode(), ""));
                if (nameAndCode.contains(kw)) {
                    directMatches.add(p.getId());
                } else if (!normalizeSearch(catName + " " + Objects.toString(p.getDescription(), "")).contains(kw)) {
                    continue;
                }
            }
            if (inStockOnly && v.getAvailableQty() <= 0) {
                continue;
            }
            if (!matchesPriceRange(v.getFlashSaleDisplayPrice(), pr)) {
                continue;
            }
            views.add(v);
        }

        if ("price_asc".equalsIgnoreCase(sort)) {
            views.sort(Comparator.comparing(ShopProductView::getFlashSaleDisplayPrice));
        } else if ("price_desc".equalsIgnoreCase(sort)) {
            views.sort(Comparator.comparing(ShopProductView::getFlashSaleDisplayPrice).reversed());
        } else if ("rating".equalsIgnoreCase(sort)) {
            views.sort(Comparator.comparingDouble(ShopProductView::getAvgRating).reversed()
                    .thenComparing(Comparator.comparingInt(ShopProductView::getReviewCount).reversed()));
        } else {
            // Ưu tiên tên và mã sản phẩm trước các kết quả chỉ khớp mô tả hoặc danh mục.
            views.sort(Comparator.comparing((ShopProductView v) -> !directMatches.contains(v.getProduct().getId()))
                    .thenComparing(v -> !v.isInStock())
                    .thenComparingInt(v -> v.getProduct().getId()));
        }

        return views;
    }

    public List<ShopProductView> quickSearch(String keyword, int limit) {
        String kw = (keyword != null) ? keyword.trim() : "";
        if (kw.isEmpty()) {
            return List.of();
        }
        List<ShopProductView> matches = browseProducts(kw, null, "default", "", false);
        int cap = Math.max(1, limit);
        return matches.size() <= cap ? matches : matches.subList(0, cap);
    }

    private boolean matchesPriceRange(BigDecimal price, String priceRange) {
        if (priceRange == null || priceRange.isEmpty()) {
            return true;
        }
        BigDecimal safePrice = (price != null) ? price : BigDecimal.ZERO;
        BigDecimal m5 = new BigDecimal("5000000");
        BigDecimal m20 = new BigDecimal("20000000");
        BigDecimal m30 = new BigDecimal("30000000");
        switch (priceRange) {
            case "under_5m":
                return safePrice.compareTo(m5) < 0;
            case "5m_20m":
                return safePrice.compareTo(m5) >= 0 && safePrice.compareTo(m20) <= 0;
            case "20m_30m":
                return safePrice.compareTo(m20) > 0 && safePrice.compareTo(m30) <= 0;
            case "over_30m":
                return safePrice.compareTo(m30) > 0;
            default:
                return true;
        }
    }

    public ShopProductView getProductView(int productId) {
        if (catalogCacheTtlMs > 0) {
            for (ShopProductView v : getBaseCatalogViews()) {
                if (v != null && v.getProduct() != null && Integer.valueOf(productId).equals(v.getProduct().getId())) {
                    return v;
                }
            }
            return null;
        }
        return runInTransaction(() -> {
            ProductInfo p = productInfoDAO.findById(ProductInfo.class, productId);
            if (p == null || !Integer.valueOf(1).equals(p.getActiveFlag())) {
                return null;
            }
            String catName = (p.getCate() != null && p.getCate().getName() != null) ? p.getCate().getName() : "Khác";
            Integer catId = (p.getCate() != null) ? p.getCate().getId() : null;

            List<ProductInStock> stocks = productInStockDAO.findByProperty("product.id", productId);
            ProductInStock stock = (stocks != null && !stocks.isEmpty()) ? stocks.get(0) : null;
            int qty = (stock != null && stock.getQty() != null) ? Math.max(0, stock.getQty()) : 0;
            BigDecimal costFallback = (stock != null) ? stock.getPrice() : BigDecimal.ZERO;
            BigDecimal sellPrice = p.resolveSellPrice(costFallback);
            ReviewService.RatingSummary rs = reviewService.getProductRatingSummary(productId);

            return new ShopProductView(
                    p,
                    catName,
                    catId,
                    sellPrice,
                    qty,
                    p.getEffectiveWarrantyMonths(),
                    rs.getAverage(),
                    rs.getCount()
            );
        });
    }

    public List<ShopProductView> findRelatedFromCatalog(List<ShopProductView> catalog, int productId, Integer categoryId, int limit) {
        List<ShopProductView> related = new ArrayList<>();
        if (catalog == null || catalog.isEmpty()) return related;
        for (ShopProductView v : catalog) {
            if (v != null && v.getProduct() != null && !Objects.equals(v.getProduct().getId(), productId)
                    && (categoryId == null || Objects.equals(v.getCategoryId(), categoryId))) {
                related.add(v);
                if (related.size() >= limit) return related;
            }
        }
        for (ShopProductView v : catalog) {
            if (v == null || v.getProduct() == null) continue;
            boolean already = Objects.equals(v.getProduct().getId(), productId)
                    || related.stream().anyMatch(r -> Objects.equals(r.getProduct().getId(), v.getProduct().getId()));
            if (!already) {
                related.add(v);
                if (related.size() >= limit) break;
            }
        }
        return related;
    }

    public List<ShopProductView> findRelatedProducts(int productId, Integer categoryId, int limit) {
        List<ShopProductView> sameCategory = browseProducts("", categoryId, "default");
        List<ShopProductView> related = new ArrayList<>();
        for (ShopProductView v : sameCategory) {
            if (!Objects.equals(v.getProduct().getId(), productId)) {
                related.add(v);
                if (related.size() >= limit) break;
            }
        }
        if (related.size() < limit) {
            for (ShopProductView v : browseProducts("", null, "default")) {
                boolean already = Objects.equals(v.getProduct().getId(), productId)
                        || related.stream().anyMatch(r -> Objects.equals(r.getProduct().getId(), v.getProduct().getId()));
                if (!already) {
                    related.add(v);
                    if (related.size() >= limit) break;
                }
            }
        }
        return related;
    }

    private Map<Integer, ProductInStock> buildStockMap() {
        List<ProductInStock> stocks = productInStockDAO.findAll("", null, null);
        Map<Integer, ProductInStock> map = new HashMap<>();
        if (stocks != null) {
            for (ProductInStock s : stocks) {
                if (s.getProduct() != null && s.getProduct().getId() != null) {
                    map.put(s.getProduct().getId(), s);
                }
            }
        }
        return map;
    }
}
