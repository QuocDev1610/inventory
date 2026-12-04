package inventory.validate;

import inventory.dao.entity.Invoice;
import inventory.service.InvoiceService;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.ValidationUtils;
import org.springframework.validation.Validator;

import java.math.BigDecimal;
import java.util.List;

@Component
public class InvoiceValidator implements Validator {
    private final InvoiceService invoiceService;

    public InvoiceValidator(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @Override
    public boolean supports(Class<?> aClass) {
        return Invoice.class.isAssignableFrom(aClass);
    }

    @Override
    public void validate(Object target, Errors errors) {
        Invoice invoice = (Invoice) target;
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "code", "msg.required");
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "qty", "msg.required");
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "price", "msg.required");

        if (invoice.getProduct() == null || invoice.getProduct().getId() == null) {
            errors.rejectValue("product.id", "msg.required", "Vui lòng chọn sản phẩm.");
        }

        if (invoice.getCode() != null && !invoice.getCode().isBlank()) {
            List<Invoice> results = invoiceService.FindByProperties(invoice.getCode().trim());
            if (results != null && !results.isEmpty()) {
                Invoice existing = results.get(0);
                if (invoice.getId() == null || !invoice.getId().equals(existing.getId())) {
                    errors.rejectValue("code", "msg.code.exist");
                }
            }
        }

        if (invoice.getQty() != null && invoice.getQty() <= 0) {
            errors.rejectValue("qty", "msg.wrong.format", "Số lượng phải lớn hơn 0.");
        }
        if (invoice.getPrice() != null && invoice.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            errors.rejectValue("price", "msg.wrong.format", "Giá phải lớn hơn 0.");
        }
        if (invoice.getFromdate() != null && invoice.getTodate() != null
                && invoice.getFromdate().after(invoice.getTodate())) {
            errors.rejectValue("fromdate", "msg.wrong.date");
        }
    }
}