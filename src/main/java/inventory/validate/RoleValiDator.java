package inventory.validate;

import inventory.dao.entity.Role;
import inventory.service.RoleService;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.ValidationUtils;
import org.springframework.validation.Validator;

import java.util.List;

@Component
public class RoleValiDator implements Validator {
    private final RoleService roleService;

    public RoleValiDator(RoleService roleService) {
        this.roleService = roleService;
    }

    @Override
    public boolean supports(Class<?> clazz) {
        return Role.class.isAssignableFrom(clazz);
    }

    @Override
    public void validate(Object o, Errors errors) {
        Role role = (Role) o;

        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "roleName", "msg.required");
        ValidationUtils.rejectIfEmptyOrWhitespace(errors, "description", "msg.required");

        if (role.getRoleName() != null && !role.getRoleName().isBlank()) {
            List<Role> roles = roleService.FindByProperty("roleName", role.getRoleName().trim());
            if (roles != null && !roles.isEmpty()) {
                if (role.getId() == null || !roles.get(0).getId().equals(role.getId())) {
                    errors.rejectValue("roleName", "msg.code.exist");
                }
            }
        }
    }
}