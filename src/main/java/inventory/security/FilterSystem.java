package inventory.security;

import com.fasterxml.jackson.databind.ObjectMapper;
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

    @Override  // cho phép font gọi back-end
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String url = request.getServletPath();
        boolean isApiRequest = url.startsWith("/api/");
        HttpSession session = request.getSession(false);
        User user = (session != null) ? (User) session.getAttribute(constant.userInf) : null;


        if (user == null) {
            if (isApiRequest) {
                writeJsonError(response, HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
            } else {
                response.sendRedirect(request.getContextPath() + "/login");
            }
            return false;
        }

        // 2. Các đường dẫn chung cho mọi tài khoản đã đăng nhập
        if (url.equals("/") || url.equals("/home") || url.equals("/dashboard")
                || url.startsWith("/api/ai/") || url.startsWith("/api/dashboard/")
                || url.equals("/profile") || url.startsWith("/profile/")) {
            return true;
        }

        // 3. Kiểm tra quyền dựa trên danh sách URL đã lưu sẵn trong Session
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

    private String mapApiToModuleUrl(String url) {
        if (url.equals("/api/category/check")) return "/category/list";
        if (url.equals("/api/check-code")) return "/product-info/list";
        if (url.equals("/api/goods-receipt/check")) return "/goods-receipt/list";
        if (url.equals("/api/goods-issue/check")) return "/goods-issue/list";
        if (url.equals("/api/user/check")) return "/user/list";
        if (url.equals("/api/role/check")) return "/role/list";
        if (url.equals("/api/supplier/check")) return "/supplier/list";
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