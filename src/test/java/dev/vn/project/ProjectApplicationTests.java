package dev.vn.project;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Kiểm tra nhẹ: không khởi động toàn bộ Spring context (tránh phụ thuộc MySQL khi build).
 * Chỉ đảm bảo lớp main thật sự là inventory.ProjectApplication.
 */
class ProjectApplicationTests {

	@Test
	void mainClassIsAnnotated() {
		assertNotNull(inventory.ProjectApplication.class.getAnnotation(SpringBootApplication.class));
	}

}
