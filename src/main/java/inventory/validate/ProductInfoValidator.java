package inventory.validate;

import inventory.dao.entity.ProductInfo;
import inventory.service.ProductService;
import org.apache.commons.io.FilenameUtils;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.ValidationUtils;
import org.springframework.validation.Validator;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class ProductInfoValidator implements Validator {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024; // 5MB

    private final ProductService productService;

    public ProductInfoValidator(ProductService productService) {
        this.productService = productService;
    }

    @Override
    public boolean supports(Class<?> aClass) {
        return ProductInfo.class.isAssignableFrom(aClass);
    }

    @Override
    public void validate(Object target, Errors errors) {
        ProductInfo productInfo = (ProductInfo) target;
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "name", "msg.required");
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "code", "msg.required");
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "description", "msg.required");

        if (productInfo.getCate() == null || productInfo.getCate().getId() == null) {
            errors.rejectValue("cate.id", "msg.required", "Vui lòng chọn danh mục.");
        }
        if (productInfo.getSellPrice() != null && productInfo.getSellPrice().signum() < 0) {
            errors.rejectValue("sellPrice", "msg.invalid", "Giá bán niêm yết không được âm.");
        }
        if (productInfo.getWarrantyMonths() != null && productInfo.getWarrantyMonths() < 0) {
            errors.rejectValue("warrantyMonths", "msg.invalid", "Thời hạn bảo hành không hợp lệ.");
        }

        if (productInfo.getCode() != null && !productInfo.getCode().isBlank()) {
            List<ProductInfo> results = productService.FindByCodeProduct(productInfo.getCode().trim());
            if (results != null && !results.isEmpty()) {
                ProductInfo existing = results.get(0);
                if (productInfo.getId() == null || !productInfo.getId().equals(existing.getId())) {
                    errors.rejectValue("code", "msg.code.exist");
                }
            }
        }

        MultipartFile file = productInfo.getMultipartFile();
        if (file != null && !file.isEmpty()) {
            String originalName = file.getOriginalFilename();
            String ext = (originalName != null)
                    ? FilenameUtils.getExtension(originalName).toLowerCase(Locale.ROOT)
                    : "";
            String contentType = file.getContentType();

            if (!ALLOWED_EXTENSIONS.contains(ext) || contentType == null || !ALLOWED_MIME_TYPES.contains(contentType)) {
                errors.rejectValue("multipartFile", "msg.wrong.multipartfile",
                        "Chỉ hỗ trợ ảnh định dạng JPG, JPEG, PNG, GIF, WEBP.");
            } else if (file.getSize() > MAX_FILE_SIZE_BYTES) {
                errors.rejectValue("multipartFile", "msg.wrong.multipartfile",
                        "Kích thước ảnh tối đa là 5MB.");
            }
        }
    }
}