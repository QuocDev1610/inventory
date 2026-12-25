package inventory.service;

import inventory.dao.ProductReviewDAO;
import inventory.dao.SalesOrderDAO;
import inventory.dao.UserDAO;
import inventory.dao.entity.ProductInfo;
import inventory.dao.entity.ProductReview;
import inventory.dao.entity.User;
import inventory.dao.productInfoDA0;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@Transactional
public class ReviewService {
    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);

    private final ProductReviewDAO reviewDAO;
    private final productInfoDA0 productInfoDAO;
    private final UserDAO userDAO;
    private final SalesOrderDAO salesOrderDAO;

    public ReviewService(ProductReviewDAO reviewDAO,
                         productInfoDA0 productInfoDAO,
                         UserDAO userDAO,
                         SalesOrderDAO salesOrderDAO) {
        this.reviewDAO = reviewDAO;
        this.productInfoDAO = productInfoDAO;
        this.userDAO = userDAO;
        this.salesOrderDAO = salesOrderDAO;
    }

    public static class RatingSummary {
        private final double average;
        private final int count;
        private final Map<Integer, Integer> starCounts;

        public RatingSummary(double average, int count, Map<Integer, Integer> starCounts) {
            this.average = average;
            this.count = count;
            this.starCounts = starCounts;
        }

        public double getAverage() { return average; }
        public int getCount() { return count; }
        public Map<Integer, Integer> getStarCounts() { return starCounts; }

        public int getStarPercent(int star) {
            if (count <= 0) return 0;
            return (int) Math.round((starCounts.getOrDefault(star, 0) * 100.0) / count);
        }
    }

    @Transactional(readOnly = true)
    public List<ProductReview> findByProductId(int productId) {
        return reviewDAO.findByProductId(productId);
    }

    @Transactional(readOnly = true)
    public Set<Integer> resolveVerifiedReviewIds(int productId, List<ProductReview> reviews) {
        Set<Integer> verifiedIds = new HashSet<>();
        if (reviews == null || reviews.isEmpty()) {
            return verifiedIds;
        }
        for (ProductReview r : reviews) {
            if (r == null || r.getId() == null) continue;
            if (Boolean.TRUE.equals(r.getVerifiedPurchase())) {
                verifiedIds.add(r.getId());
            } else if (r.getUser() != null && r.getUser().getId() != null
                    && salesOrderDAO != null
                    && salesOrderDAO.hasCustomerPurchasedProduct(r.getUser().getId(), productId)) {
                verifiedIds.add(r.getId());
            }
        }
        return verifiedIds;
    }

    public int voteHelpful(int reviewId, boolean add) {
        ProductReview review = reviewDAO.findById(ProductReview.class, reviewId);
        if (review == null || !Integer.valueOf(1).equals(review.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy đánh giá.");
        }
        int current = review.getEffectiveHelpfulCount();
        int updated = add ? current + 1 : Math.max(0, current - 1);
        review.setHelpfulCount(updated);
        review.setUpdateDate(Instant.now());
        reviewDAO.update(review);
        return updated;
    }

    @Transactional(readOnly = true)
    public RatingSummary getProductRatingSummary(int productId) {
        List<ProductReview> reviews = reviewDAO.findByProductId(productId);
        return buildSummary(reviews);
    }

    public RatingSummary summarizeReviews(List<ProductReview> reviews) {
        return buildSummary(reviews);
    }

    @Transactional(readOnly = true)
    public Map<Integer, RatingSummary> getAllProductRatingSummaries() {
        List<ProductReview> all = reviewDAO.findAll("", null, null);
        Map<Integer, List<ProductReview>> grouped = new HashMap<>();
        if (all != null) {
            for (ProductReview r : all) {
                if (r.getProduct() != null && r.getProduct().getId() != null) {
                    grouped.computeIfAbsent(r.getProduct().getId(), k -> new ArrayList<>()).add(r);
                }
            }
        }
        Map<Integer, RatingSummary> result = new HashMap<>();
        for (Map.Entry<Integer, List<ProductReview>> entry : grouped.entrySet()) {
            result.put(entry.getKey(), buildSummary(entry.getValue()));
        }
        return result;
    }

    public ProductReview submitReview(int productId, int userId, int rating, String comment) {
        return submitReview(productId, userId, rating, comment, null);
    }

    public ProductReview submitReview(int productId, int userId, int rating, String comment, List<String> imageUrls) {
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Điểm đánh giá phải từ 1 đến 5 sao.");
        }
        if (comment == null || comment.trim().length() < 15) {
            throw new IllegalArgumentException("Nội dung đánh giá phải có ít nhất 15 ký tự.");
        }

        ProductInfo product = productInfoDAO.findById(ProductInfo.class, productId);
        if (product == null || !Integer.valueOf(1).equals(product.getActiveFlag())) {
            throw new IllegalArgumentException("Sản phẩm không tồn tại.");
        }
        User user = userDAO.findById(User.class, userId);
        if (user == null || !Integer.valueOf(1).equals(user.getActiveFlag())) {
            throw new IllegalArgumentException("Tài khoản người dùng không hợp lệ.");
        }

        String sanitizedImages = sanitizeImageUrls(imageUrls);
        boolean verified = salesOrderDAO.hasCustomerPurchasedProduct(userId, productId);
        List<ProductReview> existing = reviewDAO.findByProductAndUser(productId, userId);
        Instant now = Instant.now();

        if (existing != null && !existing.isEmpty()) {
            ProductReview review = existing.get(0);
            review.setRating(rating);
            review.setComment(comment.trim());
            if (sanitizedImages != null) {
                review.setImageUrls(sanitizedImages);
            }
            review.setVerifiedPurchase(verified || Boolean.TRUE.equals(review.getVerifiedPurchase()));
            review.setUpdateDate(now);
            reviewDAO.update(review);
            log.info("Updated review productId={} userId={} rating={}", productId, userId, rating);
            return review;
        }

        ProductReview review = new ProductReview();
        review.setProduct(product);
        review.setUser(user);
        review.setRating(rating);
        review.setComment(comment.trim());
        review.setImageUrls(sanitizedImages);
        review.setVerifiedPurchase(verified);
        review.setActiveFlag(1);
        review.setCreateDate(now);
        review.setUpdateDate(now);
        reviewDAO.save(review);
        log.info("Created review productId={} userId={} rating={} verified={}", productId, userId, rating, verified);
        return review;
    }

    private String sanitizeImageUrls(List<String> imageUrls) {
        if (imageUrls == null || imageUrls.isEmpty()) {
            return null;
        }
        List<String> valid = new ArrayList<>();
        for (String url : imageUrls) {
            if (url == null) continue;
            String trimmed = url.trim();
            if ((trimmed.startsWith("/upload/") || trimmed.startsWith("/assets/")) && valid.size() < 4) {
                valid.add(trimmed);
            }
        }
        return valid.isEmpty() ? null : String.join("|", valid);
    }

    private RatingSummary buildSummary(List<ProductReview> reviews) {
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        for (int s = 5; s >= 1; s--) {
            counts.put(s, 0);
        }
        if (reviews == null || reviews.isEmpty()) {
            return new RatingSummary(0.0, 0, counts);
        }
        int totalScore = 0;
        for (ProductReview r : reviews) {
            int star = (r.getRating() != null) ? Math.max(1, Math.min(5, r.getRating())) : 5;
            totalScore += star;
            counts.put(star, counts.get(star) + 1);
        }
        double avg = Math.round((totalScore * 10.0) / reviews.size()) / 10.0;
        return new RatingSummary(avg, reviews.size(), counts);
    }
}
