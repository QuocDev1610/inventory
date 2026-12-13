package inventory.controller;

import inventory.dao.UserDAO;
import inventory.dao.entity.User;
import inventory.service.MemberLoyaltyService;
import inventory.service.UserService;
import inventory.utils.HashingPassword;
import inventory.utils.constant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.HttpSession;
import java.time.Instant;

@Controller
@Transactional
public class ProfileController {
    private final UserService userService;
    private final UserDAO userDAO;
    private MemberLoyaltyService memberLoyaltyService;

    public ProfileController(UserService userService, UserDAO userDAO) {
        this.userService = userService;
        this.userDAO = userDAO;
    }

    @Autowired(required = false)
    public void setMemberLoyaltyService(MemberLoyaltyService memberLoyaltyService) {
        this.memberLoyaltyService = memberLoyaltyService;
    }

    @GetMapping("/profile")
    public String viewProfile(Model model, HttpSession session) {
        User sessionUser = (User) session.getAttribute(constant.userInf);
        if (sessionUser == null) return "redirect:/login";

        User freshUser = userService.findById(sessionUser.getId());
        model.addAttribute("profileUser", freshUser != null ? freshUser : sessionUser);
        if (memberLoyaltyService != null) {
            model.addAttribute("loyaltyProfile", memberLoyaltyService.getProfile(sessionUser.getId()));
        }

        if (session.getAttribute(constant.MSG_SUCCESS) != null) {
            model.addAttribute(constant.MSG_SUCCESS, session.getAttribute(constant.MSG_SUCCESS));
            session.removeAttribute(constant.MSG_SUCCESS);
        }
        if (session.getAttribute(constant.MSG_ERROR) != null) {
            model.addAttribute(constant.MSG_ERROR, session.getAttribute(constant.MSG_ERROR));
            session.removeAttribute(constant.MSG_ERROR);
        }
        return "profile";
    }

    @PostMapping("/profile/update")
    public String updateProfile(@RequestParam String name,
                                @RequestParam String email,
                                HttpSession session) {
        User sessionUser = (User) session.getAttribute(constant.userInf);
        if (sessionUser == null) return "redirect:/login";

        if (name == null || name.isBlank() || email == null || email.isBlank()) {
            session.setAttribute(constant.MSG_ERROR, "Họ tên và email không được để trống.");
            return "redirect:/profile";
        }
        String cleanName = name.trim();
        String cleanEmail = email.trim();
        if (cleanName.length() < 2 || cleanName.length() > 100) {
            session.setAttribute(constant.MSG_ERROR, "Họ tên phải có độ dài từ 2 đến 100 ký tự.");
            return "redirect:/profile";
        }
        if (!cleanEmail.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            session.setAttribute(constant.MSG_ERROR, "Định dạng email không hợp lệ (VD: tenban@gmail.com).");
            return "redirect:/profile";
        }

        User existing = userDAO.findById(User.class, sessionUser.getId());
        if (existing == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy tài khoản.");
            return "redirect:/profile";
        }

        existing.setName(cleanName);
        existing.setEmail(cleanEmail);
        existing.setUpdateDate(Instant.now());
        userDAO.update(existing);

        sessionUser.setName(existing.getName());
        sessionUser.setEmail(existing.getEmail());
        session.setAttribute(constant.userInf, sessionUser);
        session.setAttribute(constant.MSG_SUCCESS, "Đã cập nhật thông tin cá nhân thành công!");
        return "redirect:/profile";
    }

    @PostMapping("/profile/change-password")
    public String changePassword(@RequestParam String currentPassword,
                                 @RequestParam String newPassword,
                                 @RequestParam String confirmPassword,
                                 HttpSession session) {
        User sessionUser = (User) session.getAttribute(constant.userInf);
        if (sessionUser == null) return "redirect:/login";

        User existing = userDAO.findById(User.class, sessionUser.getId());
        if (existing == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy tài khoản.");
            return "redirect:/profile";
        }

        String stored = existing.getPassword();
        boolean isBcrypt = stored != null && stored.startsWith("$2");
        boolean validCurrent = currentPassword != null && (isBcrypt
                ? HashingPassword.checkPassword(currentPassword, stored)
                : currentPassword.equals(stored));

        if (!validCurrent) {
            session.setAttribute(constant.MSG_ERROR, "Mật khẩu hiện tại không chính xác.");
            return "redirect:/profile";
        }
        if (newPassword == null || newPassword.length() < 6) {
            session.setAttribute(constant.MSG_ERROR, "Mật khẩu mới phải có ít nhất 6 ký tự.");
            return "redirect:/profile";
        }
        if (newPassword.equals(currentPassword)) {
            session.setAttribute(constant.MSG_ERROR, "Mật khẩu mới không được trùng với mật khẩu hiện tại.");
            return "redirect:/profile";
        }
        if (!newPassword.equals(confirmPassword)) {
            session.setAttribute(constant.MSG_ERROR, "Xác nhận mật khẩu mới chưa khớp.");
            return "redirect:/profile";
        }

        existing.setPassword(HashingPassword.hashPassword(newPassword));
        existing.setUpdateDate(Instant.now());
        userDAO.update(existing);

        session.setAttribute(constant.MSG_SUCCESS, "Đổi mật khẩu thành công!");
        return "redirect:/profile";
    }
}
