package inventory.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import inventory.dao.entity.Role;
import inventory.dao.entity.User;
import inventory.utils.constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

@Component
public class FilterSystem implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(FilterSystem.class);
    private final ObjectMapper objectMapper;

    public FilterSystem(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String url = request.getServletPath();
        boolean isApiRequest = url.startsWith("/api/");
        HttpSession session = request.getSession(false);
        User user = (session != null) ? (User) session.getAttribute(constant.userInf) : null;

        // 1. Chưa đăng nhập -> API trả 401 JSON; Web chuyển hướng /login kèm redirect nếu là luồng khách hàng
        if (user == null) {
            if (isApiRequest) {
                writeJsonError(response, HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
            } else {
                String loginUrl = request.getContextPath() + "/login";
                if (isCustomerAreaPath(url)) {
                    String fullTarget = url + (request.getQueryString() != null ? "?" + request.getQueryString() : "");
                    loginUrl += "?redirect=" + URLEncoder.encode(fullTarget, StandardCharsets.UTF_8);
                }
                response.sendRedirect(loginUrl);
            }
            return false;
        }

        // 2. Phân tách vai trò Khách hàng (CUSTOMER) với khu vực quản trị nội bộ
        Role primaryRole = (Role) session.getAttribute(constant.roleName);
        boolean isCustomer = primaryRole != null && constant.ROLE_CUSTOMER.equalsIgnoreCase(primaryRole.getRoleName());

        if (isCustomer) {
            if (isCustomerAreaPath(url) || url.equals("/profile") || url.startsWith("/profile/")) {
                return true;
            }
            log.warn("Customer access blocked: user={} url={}", user.getUserName(), url);
            if (isApiRequest) {
                writeJsonError(response, HttpStatus.FORBIDDEN, "Tài khoản khách hàng không có quyền truy cập khu vực quản trị.");
            } else if (url.equals("/dashboard") || url.equals("/home")) {
                response.sendRedirect(request.getContextPath() + "/shop");
            } else {
                response.sendRedirect(request.getContextPath() + "/access-denied");
            }
            return false;
        }

        // 3. Các đường dẫn chung cho tài khoản nội bộ đã đăng nhập (ADMIN / MANAGER / STAFF)
        if (url.equals("/") || url.equals("/home") || url.equals("/dashboard") || url.startsWith("/dashboard/")
                || url.startsWith("/api/ai/") || url.startsWith("/api/dashboard/")
                || url.equals("/profile") || url.startsWith("/profile/")
                || isCustomerAreaPath(url)) {
            return true;
        }

        // 4. Kiểm tra quyền dựa trên danh sách URL đã lưu sẵn trong Session
        @SuppressWarnings("unchecked")
        Set<String> allowedUrls = (Set<String>) session.getAttribute(constant.ALLOWED_URLS);
        @SuppressWarnings("unchecked")
        Set<String> deniedUrls = (Set<String>) session.getAttribute(constant.DENIED_URLS);

        String targetUrl = mapApiToModuleUrl(url);
        if (!hasPermission(targetUrl, allowedUrls, deniedUrls)) {
            log.warn("Access denied: user={} url={}", user.getUserName(), url);
            if (isApiRequest) {
                writeJsonError(response, HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này.");
            } else {
                response.sendRedirect(request.getContextPath() + "/access-denied");
            }
            return false;
        }

        return true;
    }

    private boolean isCustomerAreaPath(String url) {
        if (url == null) return false;
        return url.equals("/checkout") || url.startsWith("/checkout/")
                || url.equals("/my-orders") || url.startsWith("/my-orders/")
                || url.equals("/shop") || url.startsWith("/shop/")
                || url.equals("/cart") || url.startsWith("/cart/")
                || url.startsWith("/api/shop/");
    }

    private String mapApiToModuleUrl(String url) {
        if (url.equals("/api/category/check")) return "/category/list";
        if (url.equals("/api/check-code")) return "/product-info/list";
        if (url.equals("/api/goods-receipt/check")) return "/goods-receipt/list";
        if (url.equals("/api/goods-issue/check")) return "/goods-issue/list";
        if (url.equals("/api/user/check")) return "/user/list";
        if (url.equals("/api/role/check")) return "/role/list";
        if (url.equals("/api/supplier/check")) return "/supplier/list";
        if (url.equals("/api/voucher/check")) return "/voucher/list";
        if (url.startsWith("/api/stock-check/")) return "/stock-check/list";
        if (url.equals("/menu/toggle-auth")) return "/menu/list";
        return url;
    }

    private boolean hasPermission(String url, Set<String> allowedUrls, Set<String> deniedUrls) {
        if (url == null || allowedUrls == null || allowedUrls.isEmpty()) {
            return false;
        }
        String normalizedUrl = normalizePath(url);

        if (deniedUrls != null) {
            for (String denied : deniedUrls) {
                if (matchesPath(normalizedUrl, denied)) {
                    return false;
                }
            }
        }
        for (String allowed : allowedUrls) {
            if (matchesPath(normalizedUrl, allowed)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesPath(String normalizedUrl, String pattern) {
        if (pattern == null || pattern.isBlank() || "/".equals(pattern.trim())) {
            return false;
        }
        String normalizedPattern = normalizePath(pattern);
        return normalizedUrl.equals(normalizedPattern)
                || normalizedUrl.startsWith(normalizedPattern + "/");
    }

    private String normalizePath(String path) {
        String p = path.trim();
        if (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    private void writeJsonError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), Map.of("success", false, "message", message));
    }
}
