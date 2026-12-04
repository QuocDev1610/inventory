package inventory.validate;

import inventory.dao.entity.Supplier;
import inventory.service.SupplierService;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.ValidationUtils;
import org.springframework.validation.Validator;

import java.util.List;
import java.util.regex.Pattern;

@Component
public class SupplierValidator implements Validator {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private final SupplierService supplierService;

    public SupplierValidator(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @Override
    public boolean supports(Class<?> clazz) {
        return Supplier.class.isAssignableFrom(clazz);
    }

    @Override
    public void validate(Object target, Errors errors) {
        Supplier supplier = (Supplier) target;
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "code", "msg.required", "Vui lòng nhập mã nhà cung cấp.");
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "name", "msg.required", "Vui lòng nhập tên nhà cung cấp.");

        if (supplier.getCode() != null && !supplier.getCode().isBlank()) {
            List<Supplier> results = supplierService.findByCode(supplier.getCode().trim());
            if (results != null && !results.isEmpty()) {
                Supplier existing = results.get(0);
                if (supplier.getId() == null || !supplier.getId().equals(existing.getId())) {
                    errors.rejectValue("code", "msg.code.exist", "Mã nhà cung cấp đã tồn tại.");
                }
            }
        }

        if (supplier.getEmail() != null && !supplier.getEmail().isBlank()
                && !EMAIL_PATTERN.matcher(supplier.getEmail().trim()).matches()) {
            errors.rejectValue("email", "msg.wrong.format", "Định dạng email không hợp lệ.");
        }
    }
}
