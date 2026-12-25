package inventory.service;

import inventory.dao.entity.Invoice;
import inventory.utils.constant;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import inventory.utils.DateUtils;
import java.util.Date;
import java.util.List;
import java.time.ZoneId;
import org.apache.poi.ss.util.CellRangeAddress;

@Service
public class GoodsReceiptReport {

    public void exportInvoicesToExcel(List<Invoice> invoiceList, HttpServletResponse response, boolean isIssue) throws IOException {
        String prefix = isIssue ? "PhieuXuatKho_" : "PhieuNhapKho_";
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=" + prefix + DateUtils.DateToString(new Date()) + ".xlsx");
        String sheetTitle = isIssue ? "Danh Sách Xuất Kho" : "Danh Sách Nhập Kho";

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(sheetTitle);

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setBorders(headerStyle);

            XSSFFont headerFont = ((XSSFWorkbook) workbook).createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerFont.setFontHeight(11);
            headerStyle.setFont(headerFont);

            CellStyle dataStyle = workbook.createCellStyle();
            setBorders(dataStyle);

            CellStyle centerDataStyle = workbook.createCellStyle();
            centerDataStyle.cloneStyleFrom(dataStyle);
            centerDataStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle currencyStyle = workbook.createCellStyle();
            currencyStyle.cloneStyleFrom(dataStyle);
            currencyStyle.setAlignment(HorizontalAlignment.RIGHT);
            DataFormat format = workbook.createDataFormat();
            currencyStyle.setDataFormat(format.getFormat("#,##0"));

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.cloneStyleFrom(centerDataStyle);
            dateStyle.setDataFormat(format.getFormat("dd/mm/yyyy hh:mm"));
            sheet.createFreezePane(0, 1);

            Row headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(25);

            String[] headers = {
                "ID", "Mã Phiếu", "Loại Phiếu", "Sản Phẩm", "Nhà Cung Cấp",
                "Số Lượng", "Đơn Giá (VNĐ)", "Thành Tiền (VNĐ)", "Trạng Thái", "SKU", "Cập nhật lúc"
            };
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowCount = 1;
            if (invoiceList != null) {
                for (Invoice invoice : invoiceList) {
                    Row row = sheet.createRow(rowCount++);


                    Cell cell0 = row.createCell(0);
                    cell0.setCellValue(invoice.getId() != null ? invoice.getId() : 0);
                    cell0.setCellStyle(centerDataStyle);

                    Cell cell1 = row.createCell(1);
                    cell1.setCellValue(invoice.getCode() != null ? invoice.getCode() : "");
                    cell1.setCellStyle(dataStyle);

                    Cell cell2 = row.createCell(2);
                    String typeText = Integer.valueOf(constant.MSG_GOODS_RECIEPT).equals(invoice.getType())
                            ? "Nhập kho" : "Xuất kho";
                    cell2.setCellValue(typeText);
                    cell2.setCellStyle(centerDataStyle);

                    Cell cell3 = row.createCell(3);
                    String productName = (invoice.getProduct() != null && invoice.getProduct().getName() != null)
                            ? invoice.getProduct().getName() : "";
                    cell3.setCellValue(productName);
                    cell3.setCellStyle(dataStyle);

                    Cell cell4 = row.createCell(4);
                    String supplierName = (invoice.getSupplier() != null && invoice.getSupplier().getName() != null)
                            ? invoice.getSupplier().getName() : "—";
                    cell4.setCellValue(supplierName);
                    cell4.setCellStyle(dataStyle);

                    int qty = invoice.getQty() != null ? invoice.getQty() : 0;
                    BigDecimal price = invoice.getPrice() != null ? invoice.getPrice() : BigDecimal.ZERO;
                    BigDecimal total = invoice.getTotalAmount();

                    Cell cell5 = row.createCell(5);
                    cell5.setCellValue(qty);
                    cell5.setCellStyle(centerDataStyle);

                    Cell cell6 = row.createCell(6);
                    cell6.setCellValue(price.doubleValue());
                    cell6.setCellStyle(currencyStyle);

                    Cell cell7 = row.createCell(7);
                    cell7.setCellValue(total.doubleValue());
                    cell7.setCellStyle(currencyStyle);

                    Cell cell8 = row.createCell(8);
                    cell8.setCellValue(Integer.valueOf(1).equals(invoice.getActiveFlag()) ? "Hoàn Thành" : "Đã Hủy");
                    cell8.setCellStyle(centerDataStyle);

                    Cell sku = row.createCell(9);
                    sku.setCellValue(invoice.getProduct() == null ? "" : invoice.getProduct().getCode());
                    sku.setCellStyle(dataStyle);
                    Cell updated = row.createCell(10);
                    if (invoice.getUpdateDate() != null) {
                        updated.setCellValue(invoice.getUpdateDate().atZone(ZoneId.systemDefault()).toLocalDateTime());
                    }
                    updated.setCellStyle(dateStyle);
                }
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(i, Math.min(255 * 256, sheet.getColumnWidth(i) + 1000));
            }

            sheet.setAutoFilter(new CellRangeAddress(0, rowCount - 1, 0, headers.length - 1));
            ServletOutputStream outputStream = response.getOutputStream();
            workbook.write(outputStream);
            outputStream.flush();
        }
    }

    private void setBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setTopBorderColor(IndexedColors.BLACK.getIndex());
        style.setBottomBorderColor(IndexedColors.BLACK.getIndex());
        style.setLeftBorderColor(IndexedColors.BLACK.getIndex());
        style.setRightBorderColor(IndexedColors.BLACK.getIndex());
    }
}
