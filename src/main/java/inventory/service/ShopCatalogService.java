package inventory.service;

import inventory.dao.CategoryDAO;
import inventory.dao.ProductinStockDAO;
import inventory.dao.entity.Category;
import inventory.dao.entity.ProductInStock;
import inventory.dao.entity.ProductInfo;
import inventory.dao.productInfoDA0;
import inventory.model.ShopProductView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class ShopCatalogService {
    private final productInfoDA0 productInfoDAO;
    private final ProductinStockDAO productInStockDAO;
    private final CategoryDAO categoryDAO;
    private final ReviewService reviewService;

    public ShopCatalogService(productInfoDA0 productInfoDAO,
                              ProductinStockDAO productInStockDAO,
                              CategoryDAO categoryDAO,
                              ReviewService reviewService) {
        this.productInfoDAO = productInfoDAO;
        this.productInStockDAO = productInStockDAO;
        this.categoryDAO = categoryDAO;
        this.reviewService = reviewService;
    }

    public List<Category> findAllCategories() {
        List<Category> list = categoryDAO.findAll(" order by model.name asc", null, null);
        return list != null ? list : List.of();
    }

    public List<ShopProductView> browseProducts(String keyword, Integer categoryId, String sort) {
        return browseProducts(keyword, categoryId, sort, "", false);
    }

    public List<ShopProductView> browseProducts(String keyword,
                                                Integer categoryId,
                                                String sort,
                                                String priceRange,
                                                boolean inStockOnly) {
        List<ProductInfo> products = productInfoDAO.findAll(" order by model.id asc", null, null);
        if (products == null || products.isEmpty()) {
            return List.of();
        }

        Map<Integer, ProductInStock> stockMap = buildStockMap();
        Map<Integer, ReviewService.RatingSummary> ratingMap = reviewService.getAllProductRatingSummaries();

        String kw = (keyword != null) ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        String pr = (priceRange != null) ? priceRange.trim().toLowerCase(Locale.ROOT) : "";
        List<ShopProductView> views = new ArrayList<>();

        for (ProductInfo p : products) {
            Integer catId = (p.getCate() != null) ? p.getCate().getId() : null;
            String catName = (p.getCate() != null && p.getCate().getName() != null) ? p.getCate().getName() : "Khác";

            if (categoryId != null && categoryId > 0 && !categoryId.equals(catId)) {
                continue;
            }
            if (!kw.isEmpty()) {
                String haystack = ((p.getName() != null ? p.getName() : "") + " "
                        + (p.getCode() != null ? p.getCode() : "") + " "
                        + catName + " "
                        + (p.getDescription() != null ? p.getDescription() : "")).toLowerCase(Locale.ROOT);
                if (!haystack.contains(kw)) {
                    continue;
                }
            }

            ProductInStock stock = stockMap.get(p.getId());
            int qty = (stock != null && stock.getQty() != null) ? Math.max(0, stock.getQty()) : 0;
            if (inStockOnly && qty <= 0) {
                continue;
            }

            BigDecimal costFallback = (stock != null) ? stock.getPrice() : BigDecimal.ZERO;
            BigDecimal sellPrice = p.resolveSellPrice(costFallback);
            if (!matchesPriceRange(sellPrice, pr)) {
                continue;
            }

            ReviewService.RatingSummary rs = ratingMap.get(p.getId());

            views.add(new ShopProductView(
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

        if ("price_asc".equalsIgnoreCase(sort)) {
            views.sort(Comparator.comparing(ShopProductView::getSellPrice));
        } else if ("price_desc".equalsIgnoreCase(sort)) {
            views.sort(Comparator.comparing(ShopProductView::getSellPrice).reversed());
        } else if ("rating".equalsIgnoreCase(sort)) {
            views.sort(Comparator.comparingDouble(ShopProductView::getAvgRating).reversed()
                    .thenComparing(Comparator.comparingInt(ShopProductView::getReviewCount).reversed()));
        } else {
            // Mặc định: đưa hàng còn kho lên trước, sau đó theo ID
            views.sort(Comparator.comparing((ShopProductView v) -> !v.isInStock())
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
