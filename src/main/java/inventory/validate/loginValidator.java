package inventory.validate;

import inventory.dao.entity.User;
import inventory.service.UserService;
import inventory.utils.HashingPassword;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

import java.util.List;

@Component
public class loginValidator implements Validator {
    private static final String INVALID_CREDENTIALS_MSG = "Tài khoản hoặc mật khẩu không chính xác.";
    private final UserService userService;

    public loginValidator(UserService userService) {
        this.userService = userService;
    }

    @Override
    public boolean supports(Class<?> clazz) {
        return User.class.isAssignableFrom(clazz);
    }

    @Override
    public void validate(Object target, Errors errors) {
        User formUser = (User) target;

        if (formUser.getUserName() == null || formUser.getUserName().isBlank()) {
            errors.rejectValue("userName", "userName.empty", "Vui lòng nhập tài khoản.");
            return;
        }
        if (formUser.getPassword() == null || formUser.getPassword().isBlank()) {
            errors.rejectValue("password", "password.empty", "Vui lòng nhập mật khẩu.");
            return;
        }

        List<User> users = userService.FindByProperty("userName", formUser.getUserName().trim());
        if (users == null || users.isEmpty()) {
            errors.rejectValue("password", "login.invalid", INVALID_CREDENTIALS_MSG);
            return;
        }

        User userInDb = users.get(0);
        if (userInDb.getActiveFlag() == null || userInDb.getActiveFlag() == 0) {
            errors.rejectValue("userName", "userName.locked", "Tài khoản này đã bị khóa.");
            return;
        }

        String storedPassword = userInDb.getPassword();
        boolean isBcrypt = storedPassword != null && storedPassword.startsWith("$2");
        boolean matched = isBcrypt
                ? HashingPassword.checkPassword(formUser.getPassword(), storedPassword)
                : formUser.getPassword().equals(storedPassword);

        if (!matched) {
            errors.rejectValue("password", "login.invalid", INVALID_CREDENTIALS_MSG);
            return;
        }

        // Tự động chuyển mật khẩu plain-text cũ sang BCrypt ngay khi đăng nhập thành công
        if (!isBcrypt) {
            userService.upgradePasswordToBcrypt(userInDb.getId(), formUser.getPassword());
        }
    }
}