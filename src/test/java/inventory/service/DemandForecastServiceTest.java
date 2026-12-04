package inventory.service;

import inventory.dao.InvoiceDAO;
import inventory.dao.ProductinStockDAO;
import inventory.dao.entity.Invoice;
import inventory.dao.entity.ProductInStock;
import inventory.dao.entity.ProductInfo;
import inventory.dao.productInfoDA0;
import inventory.utils.constant;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

class DemandForecastServiceTest {

    @Test
    void computesDaysOfSupplyAndVietnameseRecommendationFromIssueHistory() {
        productInfoDA0 productDAO = Mockito.mock(productInfoDA0.class);
        ProductinStockDAO stockDAO = Mockito.mock(ProductinStockDAO.class);
        InvoiceDAO invoiceDAO = Mockito.mock(InvoiceDAO.class);

        ProductInfo iphone16Pro = new ProductInfo();
        iphone16Pro.setId(2);
        iphone16Pro.setCode("IP16P-128-NT");
        iphone16Pro.setName("iPhone 16 Pro 128GB Titan Tự Nhiên");
        iphone16Pro.setMinStock(10);

        ProductInfo iphone15PM = new ProductInfo();
        iphone15PM.setId(4);
        iphone15PM.setCode("IP15PM-256-BT");
        iphone15PM.setName("iPhone 15 Pro Max 256GB Titan Xanh");
        iphone15PM.setMinStock(8);

        ProductInStock stock16Pro = new ProductInStock();
        stock16Pro.setProduct(iphone16Pro);
        stock16Pro.setQty(4);
        stock16Pro.setPrice(new BigDecimal("26200000"));

        ProductInStock stock15PM = new ProductInStock();
        stock15PM.setProduct(iphone15PM);
        stock15PM.setQty(0);
        stock15PM.setPrice(new BigDecimal("27400000"));

        Instant now = Instant.now();
        Invoice issue1 = makeIssue(iphone16Pro, 8, now.minus(35, ChronoUnit.DAYS));
        Invoice issue2 = makeIssue(iphone16Pro, 10, now.minus(5, ChronoUnit.DAYS));
        Invoice issue3 = makeIssue(iphone15PM, 7, now.minus(65, ChronoUnit.DAYS));
        Invoice issue4 = makeIssue(iphone15PM, 5, now.minus(15, ChronoUnit.DAYS));

        when(productDAO.findAll(anyString(), isNull(), isNull())).thenReturn(List.of(iphone16Pro, iphone15PM));
        when(stockDAO.findAll(anyString(), isNull(), isNull())).thenReturn(List.of(stock16Pro, stock15PM));
        when(invoiceDAO.findAll(anyString(), anyMap(), isNull())).thenReturn(List.of(issue1, issue2, issue3, issue4));

        DemandForecastService service = new DemandForecastService(productDAO, stockDAO, invoiceDAO);
        DemandForecastService.ForecastSummary summary = service.buildForecast(30, 5, "", "all");

        assertEquals(2, summary.items.size());
        assertTrue(summary.totalSuggestedUnits > 0);
        assertTrue(summary.totalEstimatedBudget.compareTo(BigDecimal.ZERO) > 0);

        // Sản phẩm hết hàng (0 chiếc) phải xếp đầu tiên với mức CRITICAL
        DemandForecastService.ProductForecast first = summary.items.get(0);
        assertEquals("IP15PM-256-BT", first.getProduct().getCode());
        assertEquals("CRITICAL", first.getRiskLevel());
        assertEquals(0, first.getDaysUntilStockout());
        assertTrue(first.getSuggestedOrderQty() >= 8);
        assertTrue(first.getRecommendationText().contains("Cần nhập gấp"));

        // Sản phẩm iPhone 16 Pro (tồn 4, xuất đều 8 -> 10) phải có Days of Supply > 0 và gợi ý nhập bù
        DemandForecastService.ProductForecast second = summary.items.get(1);
        assertEquals("IP16P-128-NT", second.getProduct().getCode());
        assertNotNull(second.getDaysUntilStockout());
        assertTrue(second.getDaysUntilStockout() > 0);
        assertTrue(second.getPredictedDailyDemand() > 0);
        assertTrue(second.getSuggestedOrderQty() > 0);
        assertTrue(second.getRecommendationText().contains("iPhone 16 Pro"));
    }

    private Invoice makeIssue(ProductInfo product, int qty, Instant date) {
        Invoice inv = new Invoice();
        inv.setType(constant.MSG_GOODS_ISSUES);
        inv.setProduct(product);
        inv.setQty(qty);
        inv.setUpdateDate(date);
        return inv;
    }
}
