package inventory.Config;

import inventory.security.FilterSystem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final FilterSystem filterSystem;

    @Value("${app.upload.dir:D:/upload}")
    private String uploadDir;

    @Value("${app.cors.allowed-origins:http://localhost:8080}")
    private String[] allowedOrigins;

    public WebConfig(FilterSystem filterSystem) {
        this.filterSystem = filterSystem;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(filterSystem)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/", "/shop", "/shop/**",
                        "/w/**",
                        "/cart", "/cart/**",
                        "/api/shop/**",
                        "/api/payment/vietqr/webhook",
                        "/login", "/logout", "/register",
                        "/access-denied", "/error",
                        "/health", "/robots.txt", "/sitemap.xml",
                        "/favicon.ico", "/assets/**", "/upload/**"
                );
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize().toUri().toString();
        if (!uploadPath.endsWith("/")) uploadPath += "/";
        CacheControl revalCache = CacheControl.noCache().mustRevalidate().cachePublic();
        registry.addResourceHandler("/upload/**").addResourceLocations(uploadPath).setCacheControl(revalCache);
        registry.addResourceHandler("/assets/img/**").addResourceLocations("classpath:/static/assets/img/").setCacheControl(revalCache);
        registry.addResourceHandler("/assets/**").addResourceLocations("classpath:/static/assets/").setCacheControl(revalCache);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Content-Type", "Authorization", "X-Requested-With")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
