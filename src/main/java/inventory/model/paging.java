package inventory.model;

public class paging {
    private long totalRows;
    private int totalPages;
    private int recordPerPage = 10;
    private int currentPage = 1;
    private int previousPage;
    private int nextPage;
    private int offset;
    private int limit;

    public paging(int recordPerPage) {
        this.recordPerPage = Math.max(1, recordPerPage);
    }

    public long getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(Long totalRows) {
        this.totalRows = (totalRows != null && totalRows > 0) ? totalRows : 0L;
        this.totalPages = (int) Math.ceil((double) this.totalRows / this.recordPerPage);
        if (this.totalPages > 0 && this.currentPage > this.totalPages) {
            this.currentPage = this.totalPages;
        }
    }

    public int getTotalPages() {
        if (totalRows > 0) {
            totalPages = (int) Math.ceil((double) totalRows / recordPerPage);
        } else {
            totalPages = 0;
        }
        return totalPages;
    }

    public void setTotalPages(int totalPages) {
        this.totalPages = totalPages;
    }

    public int getRecordPerPage() {
        return recordPerPage;
    }

    public void setRecordPerPage(int recordPerPage) {
        this.recordPerPage = Math.max(1, recordPerPage);
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public void setCurrentPage(int currentPage) {
        this.currentPage = Math.max(1, currentPage);
    }

    public int getPreviousPage() {
        return Math.max(1, currentPage - 1);
    }

    public void setPreviousPage(int previousPage) {
        this.previousPage = previousPage;
    }

    public int getNextPage() {
        return (totalPages > 0) ? Math.min(totalPages, currentPage + 1) : 1;
    }

    public void setNextPage(int nextPage) {
        this.nextPage = nextPage;
    }

    public int getOffset() {
        this.offset = (Math.max(1, currentPage) - 1) * recordPerPage;
        return this.offset;
    }

    public void setOffset(int offset) {
        this.offset = Math.max(0, offset);
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        this.limit = limit;
    }
}