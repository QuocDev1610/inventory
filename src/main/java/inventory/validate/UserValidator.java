package inventory.validate;

import inventory.dao.entity.User;
import inventory.service.UserService;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.ValidationUtils;
import org.springframework.validation.Validator;

import java.util.List;
import java.util.regex.Pattern;

@Component
public class UserValidator implements Validator {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private final UserService userService;

    public UserValidator(UserService userService) {
        this.userService = userService;
    }

    @Override
    public boolean supports(Class<?> clazz) {
        return User.class.isAssignableFrom(clazz);
    }

    @Override
    public void validate(Object o, Errors errors) {
        User user = (User) o;
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "name", "msg.required");
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "userName", "msg.required");
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "email", "msg.required");

        if (user.getRoleID() == null) {
            errors.rejectValue("roleID", "msg.required", "Vui lòng chọn vai trò hệ thống.");
        }

        if (user.getEmail() != null && !user.getEmail().isBlank()
                && !EMAIL_PATTERN.matcher(user.getEmail().trim()).matches()) {
            errors.rejectValue("email", "msg.wrong.format", "Định dạng email không hợp lệ.");
        }

        if (user.getId() == null || user.getId() == 0) {
            ValidationUtils.rejectIfEmptyOrWhitespace(errors, "password", "msg.required");
        }

        if (user.getUserName() != null && !user.getUserName().isBlank()) {
            List<User> users = userService.FindByProperty("userName", user.getUserName().trim());
            if (users != null && !users.isEmpty()) {
                User existing = users.get(0);
                if (user.getId() == null || !user.getId().equals(existing.getId())) {
                    errors.rejectValue("userName", "msg.username.exist");
                }
            }
        }
    }
}
